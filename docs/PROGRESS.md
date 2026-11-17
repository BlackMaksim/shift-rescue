# ShiftRescue progress

- Дата й режим: 2026-11-17, Codex Local.
- Checkout: `C:/Users/chorn/OneDrive/Desktop/MadHacks/shift-rescue`. Гілка `codex/shift-rescue-mvp` від `d9689a2`.
- Batch 1 — **DONE**. Завершено підкрок 4. Далі Batch 2, підкрок 1: незмінні доменні типи, перевірка вхідних даних, канонічний порядок слотів і напіввідкриті інтервали. Почати після «Продовжуй».
- Зміни: точна копія плану, команди в README, Java 21 / Spring MVC / Thymeleaf, головна сторінка, інтеграційний тест, Maven Wrapper і правила для локальних файлів.
- Версії: Temurin JDK 21.0.9 із `C:/Users/chorn/.jdks/temurin-21.0.9`, Spring Boot 4.1.2, JUnit Jupiter 6.0.3, Maven Wrapper 3.3.4 (only-script), Maven 3.10.1.

## Перевірено

- `git rev-parse --show-toplevel`, `git remote get-url origin`, `git status --short --branch`, `git log -1` підтвердили правильний checkout і чистий початковий стан. SHA-256 копії плану збігся з вкладенням. Для вкладеного плану вимкнено нормалізацію кінців рядків у Git, щоб зберегти оригінальні байти у коміті.
- `java -version`, `javac -version` і `.mvnw.cmd -v` підтвердили Java 21.0.9 та Maven 3.10.1. Java налаштована в поточному процесі.
- `.mvnw.cmd -U -B -ntp test` і `.mvnw.cmd -B -ntp verify` завершилися з кодом 0. У кожному прогоні один тест Spring Boot + MockMvc підтвердив `GET /` із HTTP 200, HTML і заголовком ShiftRescue.
- `java -jar target/shift-rescue-0.1.0.jar` та `Invoke-WebRequest -Uri http://127.0.0.1:8080/ -NoProxy` підтвердили HTTP 200 із заголовком ShiftRescue. `netstat -ano -p tcp` показав, що єдиний порт процесу слухав на `127.0.0.1:8080`. Тестовий процес зупинено.
- `bash -n mvnw` пройшов у Git for Windows. Файли wrapper збігаються зі скриптами з Initializr, POSIX-скрипт має LF. Запуск на Linux/macOS очікує окремої перевірки.

## Рішення та відхилення

- Чат Codex був прив'язаний до однойменної папки в `Documentos/ChatGPT` без origin. Команди відкривали потрібну папку на Desktop як робочий каталог через дозволені виклики.
- План передбачав JUnit 5. Initializr відхилив Spring Boot 3.5.16 як нижчий за 4.0, а відкрита підтримка 3.5 завершилася. Вибрано підтримуваний Boot 4.1.2 із штатним JUnit Jupiter 6.0.3 і `spring-boot-starter-webmvc-test`. Інтеграційний тест і збірка пройшли. [Життєвий цикл Spring Boot 3.5](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)
- Maven Central: перший `test` завершився помилкою TLS `PKIX path building failed`. Повторні `test` і `verify` пройшли з чинним `Windows-ROOT` через `MAVEN_OPTS` поточного процесу. README містить умову й команди для повтору.
- Maven Central опублікував SHA-512 для ZIP 3.10.1. SHA-256 у wrapper properties обчислено з ZIP після звірки з опублікованим SHA-512.

Origin: `https://github.com/BlackMaksim/shift-rescue.git`. Віддалених змін не виконано.
