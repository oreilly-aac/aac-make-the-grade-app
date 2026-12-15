-- Seed data, idempotent: every row is created only if absent.
-- Both administrators use the password make-the-grade (salted SHA-256).
INSERT INTO administrators (userid, salt, password_hash) VALUES
    ('admin',   'mtg-admin-salt',   '63907f59df26bb3bbb39c05f26f0da457a548595eb9a6ca574f6dd312ac40989'),
    ('proctor', 'mtg-proctor-salt', 'cb37c6e70753bfde593c8084abbd540f21735a199a3ebc683e44f70d172b9ec5')
ON CONFLICT (userid) DO NOTHING;

-- 100 students s-001..s-100, 25 per school, school-1..school-4, one teacher per school t-1..t-4, school year 5.
INSERT INTO roster (student_id, school_id, teacher_id, grade_level)
SELECT 's-' || lpad(n::text, 3, '0'), 'school-' || ((n - 1) / 25 + 1), 't-' || ((n - 1) / 25 + 1), 5
FROM generate_series(1, 100) AS n
ON CONFLICT (student_id) DO NOTHING;

INSERT INTO student_tests (test_id, title, grade_level, questions) VALUES (
'year5-math-a', 'School Year 5 Math: Numbers, Logic and a Towel', 5,
'[
 {"question_id":"q1","text":"Deep Thought spent seven and a half million years working out the Answer to the Ultimate Question of Life, the Universe, and Everything. The Answer is 6 times 7. What is it?","choices":["24","42","67","76"],"answer_key":"42"},
 {"question_id":"q2","text":"The Knights Who Say Ni demand shrubberies. Each shrubbery costs 3 gold coins. How many gold coins do 4 shrubberies cost?","choices":["7","10","12","16"],"answer_key":"12"},
 {"question_id":"q3","text":"Bilbo Baggins celebrated his eleventy-first birthday, which is 111. How old will he be two birthdays later?","choices":["112","113","121","131"],"answer_key":"113"},
 {"question_id":"q4","text":"The instructions for the Holy Hand Grenade say to count to three, no more, no less, and that five is right out. True or false: five is greater than three.","choices":["True","False"],"answer_key":"True"},
 {"question_id":"q5","text":"Han Solo boasted that the Millennium Falcon made the Kessel Run in less than twelve parsecs. True or false: a parsec is a unit of time.","choices":["True","False"],"answer_key":"False"}
]')
ON CONFLICT (test_id) DO NOTHING;

INSERT INTO student_tests (test_id, title, grade_level, questions) VALUES (
'year5-science-a', 'School Year 5 Science: Swallows, Ducks and Starships', 5,
'[
 {"question_id":"q1","text":"Sir Bedevere reasons that things made of wood float in water. Which of these also floats in water?","choices":["A duck","A lead weight","An iron anvil","A glass marble"],"answer_key":"A duck"},
 {"question_id":"q2","text":"What is the airspeed velocity of an unladen European swallow? Scientists who timed real swallows found they cruise at about how many miles per hour?","choices":["About 2","About 24","About 240","About 2400"],"answer_key":"About 24"},
 {"question_id":"q3","text":"Mr. Spock comes from the planet Vulcan. Which planet in our own solar system is closest to the Sun?","choices":["Mercury","Venus","Earth","Mars"],"answer_key":"Mercury"},
 {"question_id":"q4","text":"Gollum lives in the dark under the Misty Mountains, where nothing green grows. True or false: green plants need light to make their own food.","choices":["True","False"],"answer_key":"True"},
 {"question_id":"q5","text":"Starship battles in the movies are full of roaring explosions. True or false: sound travels through the empty vacuum of space.","choices":["True","False"],"answer_key":"False"}
]')
ON CONFLICT (test_id) DO NOTHING;
