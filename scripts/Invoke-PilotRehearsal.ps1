#Requires -Version 7.0
[CmdletBinding()]
param(
    [uri] $BaseUrl = 'http://127.0.0.1:8081',
    [Parameter(Mandatory)] [PSCredential] $Credential,
    [PSCredential] $ObserverCredential
)

$ErrorActionPreference = 'Stop'
if (!$BaseUrl.IsAbsoluteUri -or $BaseUrl.AbsolutePath -ne '/' -or $BaseUrl.UserInfo -or $BaseUrl.Query -or $BaseUrl.Fragment -or
    ($BaseUrl.Scheme -ne 'https' -and !($BaseUrl.Scheme -eq 'http' -and $BaseUrl.IsLoopback))) {
    throw 'Use the root URL of the rehearsal instance over loopback HTTP or HTTPS.'
}
$origin = $BaseUrl.GetLeftPart([UriPartial]::Authority)
if ($ObserverCredential -and $ObserverCredential.UserName -ieq $Credential.UserName) {
    throw 'Use a different test account for the observer.'
}
$tempPath = Join-Path ([IO.Path]::GetTempPath()) "shiftrescue-csv-$([guid]::NewGuid().ToString('N'))"
$run = [guid]::NewGuid().ToString('N').Substring(0, 8)
$measurements = [System.Collections.Generic.List[object]]::new()

function Read-HiddenField($page, [string] $name) {
    $pattern = 'name="' + [regex]::Escape($name) + '"\s+value="([^"]+)"'
    $match = [regex]::Match($page.Content, $pattern)
    if (!$match.Success) { throw "The page is missing $name." }
    [Net.WebUtility]::HtmlDecode($match.Groups[1].Value)
}

function Open-PilotSession([PSCredential] $account) {
    $session = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
    $signIn = Invoke-WebRequest "$origin/login" -WebSession $session -TimeoutSec 10 -MaximumRedirection 0
    $result = Invoke-WebRequest "$origin/login" -Method Post -WebSession $session -TimeoutSec 10 `
        -MaximumRedirection 0 -SkipHttpErrorCheck -ErrorAction SilentlyContinue -Body @{
        username = $account.UserName
        password = $account.GetNetworkCredential().Password
        _csrf = Read-HiddenField $signIn '_csrf'
    }
    $location = [string]($result.Headers['Location'] -join '')
    if ($result.StatusCode -ne 302 -or !$location -or [uri]::new($BaseUrl, $location).AbsoluteUri -ne "$origin/events") {
        throw 'Pilot sign-in did not redirect to the saved events page on this instance.'
    }
    $index = Invoke-WebRequest "$origin/events" -WebSession $session -TimeoutSec 10 -MaximumRedirection 0
    if (!$index.Content.Contains('<h2>Saved events</h2>')) { throw 'Pilot sign-in failed.' }

    $cookie = $session.Cookies.GetCookies($BaseUrl)['JSESSIONID']
    $sessionHeaders = $result.Headers['Set-Cookie'] | Where-Object { $_ -match '^JSESSIONID=' }
    if (!$cookie -or !$cookie.HttpOnly -or !($sessionHeaders -match '(?:^|;\s*)SameSite=Lax(?:;|$)')) {
        throw 'The signed-in session cookie must be HttpOnly and use SameSite=Lax.'
    }
    if ($BaseUrl.Scheme -eq 'https' -and !$cookie.Secure) {
        throw 'The signed-in session cookie must be Secure on HTTPS.'
    }
    $session.MaximumRedirection = 5
    return $session
}

function Confirm-OwnerIsolation($observer, $event) {
    $index = Invoke-WebRequest "$origin/events" -WebSession $observer -TimeoutSec 10 -MaximumRedirection 0
    $path = ([uri] $event.Path).AbsolutePath
    if ($index.Content.Contains($path)) { throw 'The observer can see a roster owned by a different account.' }

    foreach ($target in @($event.Path, "$($event.Path)/history", "$($event.Path)/export")) {
        $response = Invoke-WebRequest $target -WebSession $observer -TimeoutSec 10 -MaximumRedirection 0 -SkipHttpErrorCheck
        if ($response.StatusCode -ne 404) { throw 'A foreign roster, its history or its export did not return 404.' }
    }
}

function Confirm-PilotLogout($session) {
    $index = Invoke-WebRequest "$origin/events" -WebSession $session -TimeoutSec 10 -MaximumRedirection 0
    $signedOut = Invoke-WebRequest "$origin/logout" -Method Post -WebSession $session -TimeoutSec 10 -MaximumRedirection 1 -Body @{
        _csrf = Read-HiddenField $index '_csrf'
    }
    if (!$signedOut.Content.Contains('You signed out.')) { throw 'The pilot did not confirm sign-out.' }
    $restricted = Invoke-WebRequest "$origin/events" -WebSession $session -TimeoutSec 10 -MaximumRedirection 1
    if (!$restricted.Content.Contains('<h2>Sign in to ShiftRescue</h2>')) {
        throw 'Saved events still opened after sign-out.'
    }
}

function New-ChainRoster([int] $blocks) {
    $people = [System.Collections.Generic.List[string]]::new()
    $shifts = [System.Collections.Generic.List[string]]::new()
    $availability = [System.Collections.Generic.List[string]]::new()
    $people.Add('volunteer_id,display_name,skills')
    $people.Add('spare,Shared AV volunteer,av')
    $shifts.Add('shift_id,role,start_at,end_at,required_skills,assigned_volunteer_id')
    $availability.Add('volunteer_id,shift_id')
    $time = [DateTimeOffset]::Parse('2026-11-18T06:00:00+00:00')
    for ($i = 1; $i -le $blocks; $i++) {
        $number = '{0:00}' -f $i
        $start = $time.ToString("yyyy-MM-dd'T'HH:mmzzz")
        $time = $time.AddMinutes(30)
        $end = $time.ToString("yyyy-MM-dd'T'HH:mmzzz")
        $people.Add("a$number,Help desk volunteer $number,support")
        $people.Add("b$number,Registration volunteer $number,support|check-in")
        $people.Add("c$number,AV volunteer $number,check-in|av")
        $shifts.Add("desk$number,Help desk $number,$start,$end,support,a$number")
        $shifts.Add("reg$number,Registration $number,$start,$end,check-in,b$number")
        $shifts.Add("av$number,AV $number,$start,$end,av,c$number")
        foreach ($pair in @("a$number,desk$number", "b$number,desk$number", "b$number,reg$number",
                           "c$number,reg$number", "c$number,av$number", "spare,av$number")) {
            $availability.Add($pair)
        }
    }
    @{ People=$people; Shifts=$shifts; Availability=$availability; Size=3*$blocks; Volunteers=3*$blocks+1 }
}

function New-DenseRoster {
    $people = [System.Collections.Generic.List[string]]::new()
    $shifts = [System.Collections.Generic.List[string]]::new()
    $availability = [System.Collections.Generic.List[string]]::new()
    $people.Add('volunteer_id,display_name,skills')
    $shifts.Add('shift_id,role,start_at,end_at,required_skills,assigned_volunteer_id')
    $availability.Add('volunteer_id,shift_id')
    for ($i = 1; $i -le 52; $i++) {
        $person = 'p{0:00}' -f $i
        $people.Add("$person,Volunteer $i,check-in")
        for ($j = 1; $j -le 48; $j++) {
            $slot = 's{0:00}' -f $j
            $availability.Add("$person,$slot")
        }
        if ($i -le 48) {
            $shifts.Add(('s{0:00},Desk {0},2026-11-18T10:00+00:00,2026-11-18T11:00+00:00,check-in,{1}' -f $i, $person))
        }
    }
    @{ People=$people; Shifts=$shifts; Availability=$availability; Size=48; Volunteers=52 }
}

function Import-RehearsalEvent($session, [string] $label, $roster) {
    $form = Invoke-WebRequest "$origin/import" -WebSession $session -TimeoutSec 10
    $volunteers = Join-Path $tempPath 'volunteers.csv'
    $shifts = Join-Path $tempPath 'shifts.csv'
    $availability = Join-Path $tempPath 'availability.csv'
    Set-Content -LiteralPath $volunteers -Value $roster.People -Encoding utf8
    Set-Content -LiteralPath $shifts -Value $roster.Shifts -Encoding utf8
    Set-Content -LiteralPath $availability -Value $roster.Availability -Encoding utf8
    $preview = Invoke-WebRequest "$origin/import" -Method Post -WebSession $session -TimeoutSec 10 -Form @{
        eventName = "Rehearsal $run - $label"
        timeZone = 'UTC'
        volunteers = Get-Item -LiteralPath $volunteers
        shifts = Get-Item -LiteralPath $shifts
        availability = Get-Item -LiteralPath $availability
        _csrf = Read-HiddenField $form '_csrf'
    }
    if (!$preview.Content.Contains('Save event')) { throw "Cannot preview $label." }
    $draft = Read-HiddenField $preview 'draftId'
    $id = [guid]::ParseExact($draft, 'D')
    $saved = Invoke-WebRequest "$origin/import/confirm" -Method Post -WebSession $session -TimeoutSec 10 -Body @{
        draftId = $draft
        _csrf = Read-HiddenField $preview '_csrf'
    }
    if (!$saved.Content.Contains("$($roster.Size) of $($roster.Size) slots currently covered.")) {
        throw "The saved $label roster is not complete."
    }
    @{ Path="$origin/events/$id"; Size=$roster.Size; Volunteers=$roster.Volunteers }
}

function Search-RehearsalEvent($session, $event, [string] $label, [string[]] $cancelled,
                              [string[]] $locks = @(), [string] $expected = '', [int] $cost = -1) {
    $page = Invoke-WebRequest $event.Path -WebSession $session -TimeoutSec 10
    $fields = @('action=repair', ('_csrf=' + [uri]::EscapeDataString((Read-HiddenField $page '_csrf'))))
    foreach ($id in $cancelled) { $fields += 'cancelledVolunteerId=' + [uri]::EscapeDataString($id) }
    foreach ($id in $locks) { $fields += 'lockedSlotIds=' + [uri]::EscapeDataString($id) }
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $body = $fields -join '&'
    $response = Invoke-WebRequest "$($event.Path)/scenario" -Method Post -WebSession $session -TimeoutSec 10 -ContentType 'application/x-www-form-urlencoded' -Body $body
    $watch.Stop()
    $result = switch -Regex ($response.Content) {
        'Minimum: \d+ changed slot' { 'OPTIMAL'; break }
        'Minimum not verified' { 'FEASIBLE_UNPROVEN'; break }
        'No valid repair with these constraints' { 'INFEASIBLE'; break }
        'Search stopped before finding a valid repair' { 'UNFINISHED'; break }
        default { throw "Unrecognized repair result for $label." }
    }
    if ($expected -and $result -ne $expected) { throw "$label expected $expected, got $result." }
    if ($cost -ge 0 -and !(($response.Content -match "Minimum: $cost changed slot"))) {
        throw "$label did not prove the expected cost of $cost."
    }
    if ($result -in @('OPTIMAL','FEASIBLE_UNPROVEN') -and !$response.Content.Contains('Verified.')) {
        throw "$label returned a proposal without verification."
    }
    if (!$expected -and $result -eq 'INFEASIBLE') { throw "$label has an obvious feasible assignment." }
    if (!$expected -and $result -eq 'OPTIMAL' -and $response.Content -notmatch 'Minimum: 3 changed slots') {
        throw "$label proved an unexpected minimum."
    }
    $requestId = $response.Headers['X-Request-ID'] -join ','
    if (!$requestId) { throw "Missing request ID for $label." }
    $measurements.Add([pscustomobject]@{
        Scenario=$label; Slots=$event.Size; Volunteers=$event.Volunteers; Result=$result
        Milliseconds=[math]::Round($watch.Elapsed.TotalMilliseconds, 1)
        RequestId=$requestId
    })
    return $response
}

function Apply-RehearsalRepair($session, $event, $proposal) {
    Invoke-WebRequest "$($event.Path)/apply" -Method Post -WebSession $session -TimeoutSec 10 -SkipHttpErrorCheck -Body @{
        draftId = Read-HiddenField $proposal 'draftId'
        _csrf = Read-HiddenField $proposal '_csrf'
    }
}

New-Item -ItemType Directory -Path $tempPath | Out-Null
try {
    $health = Invoke-WebRequest "$origin/health" -TimeoutSec 10 -MaximumRedirection 0
    if ($health.StatusCode -ne 204 -or !$health.Headers['X-Request-ID']) {
        throw 'Expected health HTTP 204 and a pilot request ID.'
    }
    $operator = Open-PilotSession $Credential
    $secondSession = Open-PilotSession $Credential
    $observer = $null
    if ($ObserverCredential) { $observer = Open-PilotSession $ObserverCredential }
    $small = Import-RehearsalEvent $operator '18 shifts' (New-ChainRoster 6)
    $medium = Import-RehearsalEvent $operator '54 shifts' (New-ChainRoster 18)
    $large = Import-RehearsalEvent $operator '96 shifts' (New-ChainRoster 32)
    $dense = Import-RehearsalEvent $operator '48 simultaneous shifts' (New-DenseRoster)

    $page = Invoke-WebRequest $small.Path -WebSession $operator -TimeoutSec 10
    $missingCsrf = Invoke-WebRequest "$($small.Path)/scenario" -Method Post -WebSession $operator `
        -TimeoutSec 10 -SkipHttpErrorCheck -Body @{ action = 'update' }
    if ($missingCsrf.StatusCode -ne 403) { throw 'A scenario submission without CSRF was accepted.' }
    $invalidSlot = Invoke-WebRequest "$($small.Path)/scenario" -Method Post -WebSession $operator -TimeoutSec 10 -SkipHttpErrorCheck -Body @{
        action = 'try'
        cancelledVolunteerId = 'a01'
        lockedSlotIds = 'av02'
        vacantSlotId = 'desk02'
        candidateVolunteerId = 'b01'
        _csrf = Read-HiddenField $page '_csrf'
    }
    if ($invalidSlot.StatusCode -ne 400 -or
        !$invalidSlot.Content.Contains('Update the scenario and choose a currently vacant slot.') -or
        $invalidSlot.Content -notmatch '<input[^>]*name="cancelledVolunteerId"[^>]*value="a01"[^>]*checked' -or
        $invalidSlot.Content -notmatch '<input[^>]*name="lockedSlotIds"[^>]*value="av02"[^>]*checked') {
        throw 'The stale replacement slot error did not preserve the valid cancellation and lock.'
    }

    $null = Search-RehearsalEvent $operator $small 'No eligible replacement' @('a01','b01') -expected INFEASIBLE
    $approved = Search-RehearsalEvent $operator $small 'One cancellation' @('a01') -expected OPTIMAL -cost 3
    $stale = Search-RehearsalEvent $secondSession $small 'Second session preview' @('a02') -expected OPTIMAL -cost 3
    $applied = Apply-RehearsalRepair $operator $small $approved
    if ($applied.StatusCode -ne 200 -or !$applied.Content.Contains('Version 2')) {
        throw 'Apply did not advance the official roster to version 2.'
    }
    $conflict = Apply-RehearsalRepair $secondSession $small $stale
    if ($conflict.StatusCode -ne 409 -or !$conflict.Content.Contains('The roster changed')) {
        throw 'The stale proposal was not rejected.'
    }
    $replay = Apply-RehearsalRepair $operator $small $approved
    if ($replay.StatusCode -ne 409) { throw 'The duplicate approval was not rejected.' }
    $export = Invoke-WebRequest "$($small.Path)/export" -WebSession $operator -TimeoutSec 10
    $rows = @($export.Content | ConvertFrom-Csv)
    $desk = $rows | Where-Object shift_id -eq 'desk01'
    if ($rows.Count -ne 18 -or ($rows.version | Where-Object { $_ -ne '2' }) -or $desk.assigned_volunteer_id -ne 'b01') {
        throw 'The export does not match the approved version and assignment.'
    }
    if ($observer) { Confirm-OwnerIsolation $observer $small }

    $null = Search-RehearsalEvent $operator $medium 'Two cancellations' @('a01','a02') -expected OPTIMAL -cost 6
    $null = Search-RehearsalEvent $operator $large 'Two cancellations at import scale' @('a01','a02') -expected OPTIMAL -cost 6
    $null = Search-RehearsalEvent $operator $large 'Registration locked' @('a01') @('reg01') -expected INFEASIBLE
    $null = Search-RehearsalEvent $operator $dense 'Dense availability' @('p01','p02','p03')
    Confirm-PilotLogout $operator
    Confirm-PilotLogout $secondSession
    if ($observer) {
        Confirm-PilotLogout $observer
        Write-Host 'Account isolation passed for the saved events list, roster, history and CSV.'
    } else {
        Write-Host 'Provide -ObserverCredential to check isolation with a second account.'
    }
    Write-Host 'Pilot health, session cookies, CSRF and sign-out passed.'
    $measurements
    Write-Host "Rehearsal $run passed. The four synthetic events remain in the rehearsal database."
} finally {
    foreach ($file in @('volunteers.csv','shifts.csv','availability.csv')) {
        $candidate = Join-Path $tempPath $file
        if (Test-Path -LiteralPath $candidate) { Remove-Item -LiteralPath $candidate }
    }
    Remove-Item -LiteralPath $tempPath
}
