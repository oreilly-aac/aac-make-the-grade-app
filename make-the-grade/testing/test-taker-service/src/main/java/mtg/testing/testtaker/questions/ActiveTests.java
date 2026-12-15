package mtg.testing.testtaker.questions;

import java.util.Optional;

/** Which student test the Test Publisher has loaded for a school year, if any yet. */
public interface ActiveTests {

    Optional<String> activeTest(int gradeLevel);
}
