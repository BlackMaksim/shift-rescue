package com.shiftrescue.demo;

import java.util.Map;
import java.util.Set;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class DemoRosterFactoryTest {

    private final Roster roster = DemoRosterFactory.create();

    @Test
    void definesTheStudentMakerFairSlotsAndOriginalAssignment() {
        assertThat(DemoRosterFactory.EVENT_NAME).isEqualTo("Student Maker Fair");
        assertThat(roster.slots()).extracting(
                ShiftSlot::id, ShiftSlot::role,
                slot -> slot.start().toString(), slot -> slot.end().toString(), ShiftSlot::requiredSkills)
                .containsExactly(
                        tuple("setup", "Setup", "09:00", "10:00", Set.of("logistics")),
                        tuple("av", "AV", "10:00", "11:00", Set.of("av")),
                        tuple("desk", "Help desk", "10:00", "11:00", Set.of("support")),
                        tuple("floor", "Floor support", "10:00", "11:00", Set.of("floor")),
                        tuple("registration", "Registration", "10:00", "11:00", Set.of("check-in")),
                        tuple("teardown", "Teardown", "11:00", "12:00", Set.of("logistics")));
        assertThat(roster.originalAssignment()).isEqualTo(Map.of(
                "setup", "eli", "av", "chen", "desk", "alex", "floor", "farah", "registration", "bea", "teardown", "gio"));
    }

    @Test
    void definesEveryVolunteersSkillsAndExactAvailability() {
        assertThat(roster.volunteers()).extracting(
                Volunteer::id, Volunteer::displayName, Volunteer::skills, Volunteer::availableSlotIds)
                .containsExactly(
                        tuple("alex", "Alex", Set.of("support"), Set.of("desk")),
                        tuple("bea", "Bea", Set.of("check-in", "support"), Set.of("desk", "registration")),
                        tuple("chen", "Chen", Set.of("av", "check-in"), Set.of("registration", "av")),
                        tuple("dev", "Dev", Set.of("av"), Set.of("av", "desk")),
                        tuple("eli", "Eli", Set.of("logistics"), Set.of("setup")),
                        tuple("farah", "Farah", Set.of("floor"), Set.of("floor")),
                        tuple("gio", "Gio", Set.of("logistics"), Set.of("teardown")),
                        tuple("hana", "Hana", Set.of("support", "floor"), Set.of("floor")));
    }
}
