import { useCallback, useEffect, useState } from 'react';
import { call, HttpError } from './api.js';
import { applyTheme, initialTheme, serverTheme, storeTheme } from './theme.js';

const SESSION_KEY = 'mtg-admin-session';

// Instants are shown in the browser's own time zone, with its abbreviation.
function formatInstant(iso) {
  if (!iso) return '-';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return String(iso);
  // dateStyle and timeStyle cannot be combined with timeZoneName, so the fields are explicit.
  return date.toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    timeZoneName: 'short',
  });
}

// Calendar dates (YYYY-MM-DD) are shown exactly as stored: never parsed into
// a Date, which would shift them across time zones.
function formatDate(value) {
  return value || '-';
}

function errorText(what, err) {
  return `${what} failed: ${err instanceof HttpError ? err.message : String(err)}`;
}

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
  const [tab, setTab] = useState('tests');
  const [notice, setNotice] = useState('');

  const signIn = (s) => {
    saveSession(s);
    setNotice('');
    setTab('tests');
    setSession(s);
  };

  const signOut = useCallback((message = '') => {
    saveSession(null);
    setNotice(message);
    setSession(null);
  }, []);

  // Authorized call: adds the bearer token, and a 401 returns to sign-in.
  const api = useCallback(
    async (method, path, body) => {
      try {
        return await call(method, path, { token: session && session.token, body });
      } catch (err) {
        if (err instanceof HttpError && err.status === 401) {
          signOut('Your session has ended. Please sign in again.');
        }
        throw err;
      }
    },
    [session, signOut],
  );

  return (
    <>
      <header className="app-header">
        <h1 className="app-title">Make the Grade: Administration</h1>
        {session && (
          <span className="header-user">
            Signed in as <strong>{session.userid}</strong>
          </span>
        )}
        <ThemeToggle theme={theme} onToggle={toggleTheme} />
        {session && (
          <button type="button" className="btn btn-secondary btn-small" onClick={() => signOut()}>
            Sign out
          </button>
        )}
      </header>

      {!session ? (
        <main className="narrow">
          <SignIn onSignedIn={signIn} notice={notice} />
        </main>
      ) : (
        <main>
          <nav className="tabs" role="tablist" aria-label="Sections">
            {[
              ['tests', 'Tests'],
              ['schedule', 'Schedule'],
              ['reports', 'Reports'],
            ].map(([id, label]) => (
              <button
                key={id}
                type="button"
                role="tab"
                className="tab"
                aria-selected={tab === id}
                onClick={() => setTab(id)}
              >
                {label}
              </button>
            ))}
          </nav>
          {tab === 'tests' && <TestsPanel api={api} />}
          {tab === 'schedule' && <SchedulePanel api={api} />}
          {tab === 'reports' && <ReportsPanel api={api} />}
        </main>
      )}
    </>
  );
}

function SignIn({ onSignedIn, notice }) {
  const [userid, setUserid] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const data = await call('POST', '/svc/admin-signin-service/sign-in', {
        body: { userid: userid.trim(), password },
      });
      onSignedIn({ token: data.token, userid: data.userid || userid.trim() });
    } catch (err) {
      if (err instanceof HttpError && err.status === 401) {
        setError('Sign-in failed: the user id or password is not correct.');
      } else {
        setError(errorText('Sign-in', err));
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
          <label htmlFor="userid">User id</label>
          <input
            id="userid"
            type="text"
            autoComplete="username"
            value={userid}
            onChange={(e) => setUserid(e.target.value)}
            required
            autoFocus
          />
        </div>
        <div className="field">
          <label htmlFor="password">Password</label>
          <input
            id="password"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </div>
        {error && (
          <div className="alert alert-error" role="alert">
            {error}
          </div>
        )}
        <button type="submit" className="btn" disabled={busy || !userid.trim() || !password}>
          {busy ? 'Signing in...' : 'Sign in'}
        </button>
      </form>
      <p className="hint">
        Seeded administrators: <code>admin</code> or <code>proctor</code>, password{' '}
        <code>make-the-grade</code>.
      </p>
    </section>
  );
}

function TestsPanel({ api }) {
  const [tests, setTests] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let cancelled = false;
    api('GET', '/svc/test-admin-service/tests')
      .then((data) => !cancelled && setTests(Array.isArray(data) ? data : []))
      .catch((err) => !cancelled && setError(errorText('Loading the student tests', err)));
    return () => {
      cancelled = true;
    };
  }, [api]);

  if (error) return <div className="alert alert-error" role="alert">{error}</div>;
  if (!tests) return <p className="muted">Loading student tests...</p>;
  if (tests.length === 0) return <p className="muted">No student tests are defined.</p>;

  return (
    <>
      <h2>Student tests</h2>
      {tests.map((t) => (
        <section className="card" key={t.test_id}>
          <h3>{t.title}</h3>
          <div className="meta">
            <code>{t.test_id}</code> - school year {t.grade_level} -{' '}
            {(t.questions || []).length} questions
          </div>
          <ol className="question-list">
            {(t.questions || []).map((q) => (
              <li key={q.question_id}>
                <div>
                  {q.text} <span className="muted small">({q.question_id})</span>
                </div>
                <ul className="choice-list">
                  {(q.choices || []).map((c) => (
                    <li key={c} className={c === q.answer_key ? 'answer-key' : undefined}>
                      {c}
                      {c === q.answer_key && <span className="small"> (answer key)</span>}
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ol>
        </section>
      ))}
    </>
  );
}

function SchedulePanel({ api }) {
  const [schedule, setSchedule] = useState(null);
  const [tests, setTests] = useState([]);
  const [error, setError] = useState('');

  const [startId, setStartId] = useState('');
  const [starting, setStarting] = useState(false);
  const [startResult, setStartResult] = useState(null);

  const [newId, setNewId] = useState('');
  const [newDate, setNewDate] = useState('');
  const [scheduling, setScheduling] = useState(false);
  const [scheduleResult, setScheduleResult] = useState(null);

  const load = useCallback(async () => {
    setError('');
    try {
      const [s, t] = await Promise.all([
        api('GET', '/svc/test-admin-service/schedule'),
        api('GET', '/svc/test-admin-service/tests'),
      ]);
      setSchedule(Array.isArray(s) ? s : []);
      setTests(Array.isArray(t) ? t : []);
    } catch (err) {
      setError(errorText('Loading the schedule', err));
    }
  }, [api]);

  useEffect(() => {
    load();
  }, [load]);

  const scheduled = schedule || [];
  const scheduledIds = new Set(scheduled.map((s) => s.test_id));
  const unscheduled = tests.filter((t) => !scheduledIds.has(t.test_id));

  // Keep the dropdown selections valid as the lists change.
  useEffect(() => {
    if (!scheduled.some((s) => s.test_id === startId)) {
      const today = scheduled.find((s) => s.today);
      setStartId(today ? today.test_id : scheduled.length ? scheduled[0].test_id : '');
    }
  }, [schedule]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!unscheduled.some((t) => t.test_id === newId)) {
      setNewId(unscheduled.length ? unscheduled[0].test_id : '');
    }
  }, [schedule, tests]); // eslint-disable-line react-hooks/exhaustive-deps

  const start = async () => {
    setStarting(true);
    setStartResult(null);
    const path = `/svc/test-admin-service/schedule/${encodeURIComponent(startId)}/start`;
    try {
      const data = await api('POST', path);
      setStartResult({
        ok: true,
        text: `Started ${data.test_id || startId}: ${data.questions} questions published to the Administration Broker at ${formatInstant(data.started_at)}`,
      });
      await load();
    } catch (err) {
      setStartResult({ ok: false, text: errorText(`Starting ${startId}`, err) });
    } finally {
      setStarting(false);
    }
  };

  const addToSchedule = async (e) => {
    e.preventDefault();
    setScheduling(true);
    setScheduleResult(null);
    const body = { test_id: newId };
    if (newDate) body.scheduled_date = newDate;
    try {
      const data = await api('POST', '/svc/test-admin-service/schedule', body);
      setScheduleResult({
        ok: true,
        text: `Scheduled ${data.test_id || newId} for ${formatDate(data.scheduled_date)}.`,
      });
      setNewDate('');
      await load();
    } catch (err) {
      setScheduleResult({ ok: false, text: errorText(`Scheduling ${newId}`, err) });
    } finally {
      setScheduling(false);
    }
  };

  if (error) {
    return (
      <>
        <div className="alert alert-error" role="alert">{error}</div>
        <button type="button" className="btn btn-secondary" onClick={load}>
          Try again
        </button>
      </>
    );
  }
  if (!schedule) return <p className="muted">Loading the schedule...</p>;

  return (
    <>
      <section className="card">
        <h2>Scheduled tests</h2>
        {scheduled.length === 0 ? (
          <p className="muted">No student tests are scheduled.</p>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Student test</th>
                  <th>School year</th>
                  <th>Date</th>
                  <th>Today</th>
                  <th>Started at</th>
                </tr>
              </thead>
              <tbody>
                {scheduled.map((s) => (
                  <tr key={s.test_id}>
                    <td>
                      {s.title} <span className="muted small">({s.test_id})</span>
                    </td>
                    <td>{s.grade_level}</td>
                    <td>{formatDate(s.scheduled_date)}</td>
                    <td>{s.today ? <span className="badge">Today</span> : ''}</td>
                    <td>{s.started_at ? formatInstant(s.started_at) : <span className="muted">Not started</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="card">
        <h2>Start test day</h2>
        <p className="muted small">
          Starting a scheduled test publishes its questions so that students can begin.
        </p>
        <div className="inline-form">
          <div className="field">
            <label htmlFor="start-test">Scheduled test</label>
            <select
              id="start-test"
              value={startId}
              onChange={(e) => setStartId(e.target.value)}
              disabled={scheduled.length === 0}
            >
              {scheduled.length === 0 && <option value="">No scheduled tests</option>}
              {scheduled.map((s) => (
                <option key={s.test_id} value={s.test_id}>
                  {s.test_id} - {s.title} ({formatDate(s.scheduled_date)}
                  {s.today ? ', today' : ''})
                </option>
              ))}
            </select>
          </div>
          <button type="button" className="btn" onClick={start} disabled={!startId || starting}>
            {starting ? 'Starting...' : 'Start test day'}
          </button>
        </div>
        {startResult && (
          <div className={`alert ${startResult.ok ? 'alert-success' : 'alert-error'}`} role="status">
            {startResult.text}
          </div>
        )}
      </section>

      <section className="card">
        <h2>Schedule a student test</h2>
        <form className="inline-form" onSubmit={addToSchedule}>
          <div className="field">
            <label htmlFor="new-test">Unscheduled test</label>
            <select
              id="new-test"
              value={newId}
              onChange={(e) => setNewId(e.target.value)}
              disabled={unscheduled.length === 0}
            >
              {unscheduled.length === 0 && <option value="">Every test is scheduled</option>}
              {unscheduled.map((t) => (
                <option key={t.test_id} value={t.test_id}>
                  {t.test_id} - {t.title}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="new-date">Date (empty means today)</label>
            <input
              id="new-date"
              type="date"
              value={newDate}
              onChange={(e) => setNewDate(e.target.value)}
            />
          </div>
          <button type="submit" className="btn" disabled={!newId || scheduling}>
            {scheduling ? 'Scheduling...' : 'Schedule'}
          </button>
        </form>
        {scheduleResult && (
          <div className={`alert ${scheduleResult.ok ? 'alert-success' : 'alert-error'}`} role="status">
            {scheduleResult.text}
          </div>
        )}
      </section>
    </>
  );
}

const pct = (v) => (v === null || v === undefined ? '-' : `${Number(v).toFixed(1)}%`);
const rate = (v) => (v === null || v === undefined ? '-' : `${(Number(v) * 100).toFixed(1)}%`);
const plain = (v) => (v === null || v === undefined || v === '' ? '-' : String(v));

const REPORTS = {
  student: {
    label: 'Student report',
    columns: [
      ['student_id', 'Student'],
      ['school_id', 'School'],
      ['teacher_id', 'Teacher'],
      ['test_id', 'Student test'],
      ['answers', 'Answers', 'num'],
      ['correct', 'Correct', 'num'],
      ['percent_correct', 'Percent correct', 'num', pct],
      ['last_recorded_at', 'Last recorded at', '', formatInstant],
    ],
  },
  teacher: {
    label: 'Teacher report',
    columns: [
      ['teacher_id', 'Teacher'],
      ['school_id', 'School'],
      ['test_id', 'Student test'],
      ['students', 'Students', 'num'],
      ['answers', 'Answers', 'num'],
      ['correct', 'Correct', 'num'],
      ['percent_correct', 'Percent correct', 'num', pct],
    ],
  },
  school: {
    label: 'School report',
    columns: [
      ['school_id', 'School'],
      ['test_id', 'Student test'],
      ['students', 'Students', 'num'],
      ['answers', 'Answers', 'num'],
      ['correct', 'Correct', 'num'],
      ['percent_correct', 'Percent correct', 'num', pct],
    ],
  },
  question: {
    label: 'Question report',
    columns: [
      ['test_id', 'Student test'],
      ['question_id', 'Question'],
      ['answers', 'Answers', 'num'],
      ['correct', 'Correct', 'num'],
      ['correct_rate', 'Correct rate', 'num', rate],
    ],
  },
};

function ReportsPanel({ api }) {
  const [kind, setKind] = useState(null);
  const [report, setReport] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const fetchReport = async (k) => {
    setKind(k);
    setBusy(true);
    setError('');
    setReport(null);
    try {
      const data = await api('GET', `/svc/reporting-service/reports/${k}`);
      setReport({ kind: k, ...data });
    } catch (err) {
      setError(errorText(`The ${k} report`, err));
    } finally {
      setBusy(false);
    }
  };

  const spec = report && REPORTS[report.kind];
  const rows = (report && report.rows) || [];

  return (
    <>
      <h2>Reports</h2>
      <div className="btn-row">
        {Object.entries(REPORTS).map(([k, r]) => (
          <button
            key={k}
            type="button"
            className="btn"
            aria-pressed={kind === k}
            disabled={busy}
            onClick={() => fetchReport(k)}
          >
            {r.label}
          </button>
        ))}
      </div>
      {busy && <p className="muted">Loading the {kind} report...</p>}
      {error && <div className="alert alert-error" role="alert">{error}</div>}
      {spec && (
        <section className="card">
          <h3>{spec.label}</h3>
          <p className="meta">
            Total answers: <strong>{plain(report.answers)}</strong>
            {report.test_id && (
              <>
                {' '}- student test <code>{report.test_id}</code>
              </>
            )}
            {report.since && new Date(report.since).getTime() > 0 && (
              <> - since {formatInstant(report.since)}</>
            )}
          </p>
          {rows.length === 0 ? (
            <p className="muted">No answers have been recorded yet.</p>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    {spec.columns.map(([key, label, cls]) => (
                      <th key={key} className={cls || undefined}>
                        {label}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {rows.map((row, i) => (
                    <tr key={i}>
                      {spec.columns.map(([key, , cls, fmt]) => (
                        <td key={key} className={cls || undefined}>
                          {(fmt || plain)(row[key])}
                        </td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </>
  );
}
