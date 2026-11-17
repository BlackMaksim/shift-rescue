package com.shiftrescue.demo;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;

public final class DemoRosterFactory {

    public static final String EVENT_NAME = "Student Maker Fair";

    private DemoRosterFactory() {
    }

    public static Roster create() {
        List<ShiftSlot> slots = List.of(
                slot("desk", "Help desk", 10, 11, "support"),
                slot("registration", "Registration", 10, 11, "check-in"),
                slot("av", "AV", 10, 11, "av"),
                slot("setup", "Setup", 9, 10, "logistics"),
                slot("floor", "Floor support", 10, 11, "floor"),
                slot("teardown", "Teardown", 11, 12, "logistics"));

        List<Volunteer> volunteers = List.of(
                new Volunteer("alex", "Alex", Set.of("support"), Set.of("desk")),
                new Volunteer("bea", "Bea", Set.of("check-in", "support"), Set.of("desk", "registration")),
                new Volunteer("chen", "Chen", Set.of("av", "check-in"), Set.of("registration", "av")),
                new Volunteer("dev", "Dev", Set.of("av"), Set.of("av", "desk")),
                new Volunteer("eli", "Eli", Set.of("logistics"), Set.of("setup")),
                new Volunteer("farah", "Farah", Set.of("floor"), Set.of("floor")),
                new Volunteer("gio", "Gio", Set.of("logistics"), Set.of("teardown")),
                new Volunteer("hana", "Hana", Set.of("support", "floor"), Set.of("floor")));

        Map<String, String> originalAssignment = Map.of(
                "desk", "alex",
                "registration", "bea",
                "av", "chen",
                "setup", "eli",
                "floor", "farah",
                "teardown", "gio");

        return new Roster(slots, volunteers, originalAssignment);
    }

    private static ShiftSlot slot(String id, String role, int startHour, int endHour, String requiredSkill) {
        return new ShiftSlot(id, role, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0), Set.of(requiredSkill));
    }
}
