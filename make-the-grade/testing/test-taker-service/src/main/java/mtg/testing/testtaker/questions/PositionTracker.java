package mtg.testing.testtaker.questions;

/** A student's place in a student test, kept in the cache; the Test Taker is its only writer. */
public interface PositionTracker {

    /** The position for this sign-in session, reset to 0 when the session is new. */
    long position(String testId, String studentId, String sessionId);

    /** Moves the student forward one question; there is no way back. */
    long advance(String testId, String studentId);
}
