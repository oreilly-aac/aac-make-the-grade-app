package mtg.testing.studentsignin.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RosterTest {

    private final Roster roster = new Roster();

    @Test
    void holdsOneHundredStudentsInFourSchools() {
        assertThat(roster.size()).isEqualTo(100);
        assertThat(roster.find("s-001", "school-1", "t-1")).isPresent();
        assertThat(roster.find("s-025", "school-1", "t-1")).isPresent();
        assertThat(roster.find("s-026", "school-2", "t-2")).isPresent();
        assertThat(roster.find("s-100", "school-4", "t-4")).get()
                .extracting(Roster.Student::gradeLevel).isEqualTo(5);
    }

    @Test
    void rejectsAMismatchedSchoolOrTeacher() {
        assertThat(roster.find("s-001", "school-2", "t-1")).isEmpty();
        assertThat(roster.find("s-001", "school-1", "t-2")).isEmpty();
        assertThat(roster.find("s-101", "school-4", "t-4")).isEmpty();
        assertThat(roster.find(null, "school-1", "t-1")).isEmpty();
    }
}
