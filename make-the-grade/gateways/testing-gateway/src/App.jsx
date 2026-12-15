import { useCallback, useEffect, useState } from 'react';
import { call, HttpError } from './api.js';
import { applyTheme, initialTheme, serverTheme, storeTheme } from './theme.js';

const SESSION_KEY = 'mtg-student-session';
const NEXT_PATH = '/svc/test-taker-service/next';
const ANSWER_PATH = '/svc/test-taker-service/answer';

function loadSession() {
  try {
    const raw = window.sessionStorage.getItem(SESSION_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function saveSession(session) {
  try {
    if (session) window.sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
    else window.sessionStorage.removeItem(SESSION_KEY);
  } catch {
    // Session storage unavailable: the sign-in lasts until the page reloads.
  }
}

function useTheme() {
  const [theme, setTheme] = useState(() => initialTheme() || 'light');

  useEffect(() => {
    if (initialTheme()) return undefined;
    let cancelled = false;
    serverTheme().then((t) => {
      if (!cancelled) setTheme(t);
    });
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    applyTheme(theme);
  }, [theme]);

  const toggle = useCallback(() => {
    setTheme((current) => {
      const next = current === 'dark' ? 'light' : 'dark';
      storeTheme(next);
      return next;
    });
  }, []);

  return [theme, toggle];
}

function ThemeToggle({ theme, onToggle }) {
  const next = theme === 'dark' ? 'light' : 'dark';
  return (
    <button
      type="button"
      className="btn btn-secondary btn-small"
      onClick={onToggle}
      aria-label={`Switch to ${next} theme`}
      title={`Switch to ${next} theme`}
    >
      {theme === 'dark' ? 'Light theme' : 'Dark theme'}
    </button>
  );
}

export default function App() {
  const [theme, toggleTheme] = useTheme();
  const [session, setSession] = useState(loadSession);
  const [notice, setNotice] = useState('');

  const signIn = (s) => {
    const fresh = { ...s, answered: 0 };
    saveSession(fresh);
    setNotice('');
    setSession(fresh);
  };

  const signOut = useCallback((message = '') => {
    saveSession(null);
    setNotice(message);
    setSession(null);
  }, []);

  // Count each answer the service accepted (HTTP 200) in this sign-in.
  const countAnswer = useCallback(() => {
    setSession((s) => {
      const next = { ...s, answered: (s.answered || 0) + 1 };
      saveSession(next);
      return next;
    });
  }, []);

  return (
    <>
      <header className="app-header">
        <h1 className="app-title">Make the Grade</h1>
        {session && (
          <span className="header-user">
            Signed in as <strong>{session.student_id}</strong> ({session.school_id},{' '}
            {session.teacher_id})
          </span>
        )}
        <ThemeToggle theme={theme} onToggle={toggleTheme} />
      </header>
      <main className="narrow">
        {session ? (
          <TestTaking session={session} onAnswered={countAnswer} onSignOut={signOut} />
        ) : (
          <SignIn onSignedIn={signIn} notice={notice} />
        )}
      </main>
    </>
  );
}

function SignIn({ onSignedIn, notice }) {
  const [studentId, setStudentId] = useState('');
  const [schoolId, setSchoolId] = useState('');
  const [teacherId, setTeacherId] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const ready = studentId.trim() && schoolId.trim() && teacherId.trim();

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    const body = {
      student_id: studentId.trim(),
      school_id: schoolId.trim(),
      teacher_id: teacherId.trim(),
    };
    try {
      const data = await call('POST', '/svc/student-signin-service/sign-in', { body });
      onSignedIn({
        token: data.token,
        student_id: data.student_id || body.student_id,
        school_id: data.school_id || body.school_id,
        teacher_id: data.teacher_id || body.teacher_id,
        grade_level: data.grade_level,
      });
    } catch (err) {
      if (err instanceof HttpError && err.status === 401) {
        setError(
          'Sign-in failed: that student id, school id, and teacher id do not match the roster.',
        );
      } else {
        setError(`Sign-in failed: ${err.message}`);
      }
      setBusy(false);
    }
  };

  return (
    <section className="card">
      <h2>Sign in</h2>
      {notice && <div className="alert alert-info">{notice}</div>}
      <form onSubmit={submit}>
        <div className="field">
          <label htmlFor="student-id">Student id</label>
          <input
            id="student-id"
            type="text"
            autoComplete="off"
            placeholder="s-001"
            value={studentId}
            onChange={(e) => setStudentId(e.target.value)}
            required
            autoFocus
          />
        </div>
        <div className="field">
          <label htmlFor="school-id">School id</label>
          <input
            id="school-id"
            type="text"
            autoComplete="off"
            placeholder="school-1"
            value={schoolId}
            onChange={(e) => setSchoolId(e.target.value)}
            required
          />
        </div>
        <div className="field">
          <label htmlFor="teacher-id">Teacher id</label>
          <input
            id="teacher-id"
            type="text"
            autoComplete="off"
            placeholder="t-1"
            value={teacherId}
            onChange={(e) => setTeacherId(e.target.value)}
            required
          />
        </div>
        {error && (
          <div className="alert alert-error" role="alert">
            {error}
          </div>
        )}
        <button type="submit" className="btn" disabled={busy || !ready}>
          {busy ? 'Signing in...' : 'Sign in'}
        </button>
      </form>
      <div className="hint">
        <p>
          Roster student ids are <code>s-001</code> to <code>s-100</code>:
        </p>
        <ul>
          <li>
            <code>s-001</code> to <code>s-025</code>: <code>school-1</code>, teacher <code>t-1</code>
          </li>
          <li>
            <code>s-026</code> to <code>s-050</code>: <code>school-2</code>, teacher <code>t-2</code>
          </li>
          <li>
            <code>s-051</code> to <code>s-075</code>: <code>school-3</code>, teacher <code>t-3</code>
          </li>
          <li>
            <code>s-076</code> to <code>s-100</code>: <code>school-4</code>, teacher <code>t-4</code>
          </li>
        </ul>
      </div>
    </section>
  );
}

// view: { kind: 'loading' | 'question' | 'finished' | 'waiting' | 'error', ... }
function TestTaking({ session, onAnswered, onSignOut }) {
  const [view, setView] = useState({ kind: 'loading' });
  const [choice, setChoice] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');

  const handleAuth = useCallback(
    (err) => {
      if (err instanceof HttpError && err.status === 401) {
        onSignOut('Your session has ended. Please sign in again.');
        return true;
      }
      return false;
    },
    [onSignOut],
  );

  // Show a delivery from /next or /answer (status question or finished).
  const show = useCallback((delivery) => {
    if (delivery && delivery.status === 'finished') {
      setView({ kind: 'finished', delivery });
    } else if (delivery && delivery.status === 'question') {
      setView({ kind: 'question', delivery });
    } else {
      setView({ kind: 'error', message: 'The test-taker service sent an unexpected reply.' });
    }
  }, []);

  const loadNext = useCallback(async () => {
    setView({ kind: 'loading' });
    setSubmitError('');
    try {
      show(await call('GET', NEXT_PATH, { token: session.token }));
    } catch (err) {
      if (handleAuth(err)) return;
      if (err instanceof HttpError && err.status === 409) {
        setView({
          kind: 'waiting',
          message:
            (err.body && err.body.error) ||
            'No student test has been published yet. Please wait for your teacher.',
        });
      } else {
        setView({ kind: 'error', message: `Loading the next question failed: ${err.message}` });
      }
    }
  }, [session.token, show, handleAuth]);

  useEffect(() => {
    loadNext();
  }, [loadNext]);

  // A new question starts with no choice selected; a re-delivery of the same
  // question (for example after a 503) keeps the student's selection.
  const questionId = view.kind === 'question' ? view.delivery.question_id : null;
  useEffect(() => {
    setChoice('');
  }, [questionId]);

  const submit = async (e) => {
    e.preventDefault();
    if (!choice || submitting || view.kind !== 'question') return;
    setSubmitting(true);
    setSubmitError('');
    try {
      const next = await call('POST', ANSWER_PATH, {
        token: session.token,
        body: { question_id: view.delivery.question_id, answer: choice },
      });
      onAnswered();
      show(next);
    } catch (err) {
      if (handleAuth(err)) return;
      if (err instanceof HttpError && err.status === 503) {
        // Not confirmed durable: keep the selection so the student can resubmit.
        setSubmitError(
          'Your answer was not saved. Please press Submit again.' +
            (err.body && err.body.error ? ` (${err.body.error})` : ''),
        );
      } else if (err instanceof HttpError && err.status === 409) {
        const current = err.body && err.body.current;
        if (current && typeof current === 'object' && current.status) {
          show(current);
          setSubmitError('That question was already answered. Here is your current question.');
        } else {
          await loadNext();
          setSubmitError('That question was already answered. Here is your current question.');
        }
      } else {
        setSubmitError(`Submitting your answer failed: ${err.message}. Please submit again.`);
      }
    } finally {
      setSubmitting(false);
    }
  };

  if (view.kind === 'loading') {
    return <p className="muted">Loading...</p>;
  }

  if (view.kind === 'waiting' || view.kind === 'error') {
    return (
      <section className="card">
        <h2>{view.kind === 'waiting' ? 'Please wait' : 'Something went wrong'}</h2>
        <div className={`alert ${view.kind === 'waiting' ? 'alert-info' : 'alert-error'}`} role="status">
          {view.message}
        </div>
        <div className="btn-row">
          <button type="button" className="btn" onClick={loadNext}>
            Try again
          </button>
          <button type="button" className="btn btn-secondary" onClick={() => onSignOut()}>
            Sign out
          </button>
        </div>
      </section>
    );
  }

  if (view.kind === 'finished') {
    const n = session.answered || 0;
    return (
      <section className="card finished">
        <h2>You have finished the student test</h2>
        <p className="count">
          You submitted {n} {n === 1 ? 'answer' : 'answers'} in this sign-in.
        </p>
        <button type="button" className="btn" onClick={() => onSignOut()}>
          Sign out
        </button>
      </section>
    );
  }

  const q = view.delivery;
  const total = q.total || 0;
  const percent = total ? Math.round(((q.number - 1) / total) * 100) : 0;

  return (
    <section className="card">
      <div className="progress-label">
        <span>
          Question {q.number} of {total}
        </span>
      </div>
      <div
        className="progress"
        role="progressbar"
        aria-label="Progress"
        aria-valuemin={0}
        aria-valuemax={total}
        aria-valuenow={q.number - 1}
      >
        <div className="progress-bar" style={{ width: `${percent}%` }} />
      </div>
      <form onSubmit={submit}>
        <fieldset className="choices" disabled={submitting}>
          <legend className="question-text">{q.text}</legend>
          {(q.choices || []).map((c, i) => (
            <label className="choice" key={`${q.question_id}-${i}`}>
              <input
                type="radio"
                name={`answer-${q.question_id}`}
                value={c}
                checked={choice === c}
                onChange={() => setChoice(c)}
              />
              <span>{c}</span>
            </label>
          ))}
        </fieldset>
        {submitError && (
          <div className="alert alert-error" role="alert">
            {submitError}
          </div>
        )}
        <button type="submit" className="btn" disabled={!choice || submitting}>
          {submitting ? 'Submitting...' : 'Submit'}
        </button>
      </form>
    </section>
  );
}
