-- Core schema for timetable generator platform. H2 accepts this file at startup;
-- the same structure maps cleanly to PostgreSQL/MySQL with identity strategy changes.

CREATE TABLE IF NOT EXISTS teacher (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) UNIQUE NOT NULL,
  full_name VARCHAR(128) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS subject (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) UNIQUE NOT NULL,
  name VARCHAR(128) NOT NULL,
  is_lab BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS class_group (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) UNIQUE NOT NULL,
  name VARCHAR(128) NOT NULL,
  term VARCHAR(32) NOT NULL,
  free_lectures_per_week INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS room (
  id BIGINT PRIMARY KEY,
  code VARCHAR(32) UNIQUE NOT NULL,
  room_type VARCHAR(16) NOT NULL,
  capacity INT NOT NULL
);

CREATE TABLE IF NOT EXISTS teacher_subject_skill (
  id BIGINT PRIMARY KEY,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  subject_id BIGINT NOT NULL REFERENCES subject(id),
  skill_rating NUMERIC(3,1) NOT NULL CHECK (skill_rating >= 1 AND skill_rating <= 10),
  UNIQUE (teacher_id, subject_id)
);

CREATE TABLE IF NOT EXISTS class_subject_requirement (
  id BIGINT PRIMARY KEY,
  class_group_id BIGINT NOT NULL REFERENCES class_group(id),
  subject_id BIGINT NOT NULL REFERENCES subject(id),
  lectures_per_week INT NOT NULL CHECK (lectures_per_week > 0),
  is_lab BOOLEAN NOT NULL DEFAULT FALSE,
  continuous_slots_required INT NOT NULL DEFAULT 1 CHECK (continuous_slots_required > 0),
  UNIQUE (class_group_id, subject_id)
);

CREATE TABLE IF NOT EXISTS timeslot (
  id BIGINT PRIMARY KEY,
  day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
  slot_index INT NOT NULL CHECK (slot_index > 0),
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  UNIQUE (day_of_week, slot_index)
);

CREATE TABLE IF NOT EXISTS timetable (
  id VARCHAR(64) PRIMARY KEY,
  term VARCHAR(32),
  generated_at TIMESTAMP NOT NULL,
  score NUMERIC(10,2) NOT NULL,
  rank_index INT CHECK (rank_index BETWEEN 1 AND 3)
);

CREATE TABLE IF NOT EXISTS lecture_assignment (
  id BIGINT PRIMARY KEY,
  timetable_id VARCHAR(64) NOT NULL REFERENCES timetable(id),
  class_group_id BIGINT NOT NULL REFERENCES class_group(id),
  subject_id BIGINT NOT NULL REFERENCES subject(id),
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  room_id BIGINT REFERENCES room(id),
  timeslot_id BIGINT NOT NULL REFERENCES timeslot(id),
  is_lab BOOLEAN NOT NULL DEFAULT FALSE,
  continuous_group_id VARCHAR(64),
  assignment_type VARCHAR(32) NOT NULL DEFAULT 'REGULAR'
);

CREATE TABLE IF NOT EXISTS teacher_absence (
  id BIGINT PRIMARY KEY,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  absent_date DATE NOT NULL,
  reason VARCHAR(256),
  created_at TIMESTAMP NOT NULL,
  UNIQUE (teacher_id, absent_date)
);

CREATE TABLE IF NOT EXISTS substitution_log (
  id BIGINT PRIMARY KEY,
  original_lecture_assignment_id BIGINT NOT NULL REFERENCES lecture_assignment(id),
  absent_teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  replacement_teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  applied_at TIMESTAMP NOT NULL,
  strategy VARCHAR(32) NOT NULL,
  delta_score NUMERIC(10,2) NOT NULL
);

CREATE TABLE IF NOT EXISTS lecture_feedback (
  id BIGINT PRIMARY KEY,
  lecture_assignment_id BIGINT,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  subject_id BIGINT NOT NULL REFERENCES subject(id),
  class_group_id BIGINT NOT NULL REFERENCES class_group(id),
  lecture_date DATE NOT NULL,
  rating NUMERIC(3,1) NOT NULL CHECK (rating >= 1 AND rating <= 10),
  submitted_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS teacher_monthly_rating (
  id BIGINT PRIMARY KEY,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  month_key VARCHAR(7) NOT NULL,
  overall_rating NUMERIC(4,2) NOT NULL,
  lectures_count INT NOT NULL,
  UNIQUE (teacher_id, month_key)
);

CREATE TABLE IF NOT EXISTS teacher_subject_monthly_rating (
  id BIGINT PRIMARY KEY,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  subject_id BIGINT NOT NULL REFERENCES subject(id),
  month_key VARCHAR(7) NOT NULL,
  subject_rating NUMERIC(4,2) NOT NULL,
  lectures_count INT NOT NULL,
  UNIQUE (teacher_id, subject_id, month_key)
);

CREATE TABLE IF NOT EXISTS teacher_monthly_load (
  id BIGINT PRIMARY KEY,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  month_key VARCHAR(7) NOT NULL,
  regular_lectures INT NOT NULL DEFAULT 0,
  substitution_lectures INT NOT NULL DEFAULT 0,
  extra_vacant_lectures INT NOT NULL DEFAULT 0,
  UNIQUE (teacher_id, month_key)
);

CREATE TABLE IF NOT EXISTS payroll_increment (
  id BIGINT PRIMARY KEY,
  teacher_id BIGINT NOT NULL REFERENCES teacher(id),
  month_key VARCHAR(7) NOT NULL,
  base_increment NUMERIC(10,2) NOT NULL,
  extra_lecture_increment NUMERIC(10,2) NOT NULL,
  total_increment NUMERIC(10,2) NOT NULL,
  computed_at TIMESTAMP NOT NULL,
  UNIQUE (teacher_id, month_key)
);

CREATE INDEX IF NOT EXISTS idx_assignment_teacher_timeslot ON lecture_assignment (teacher_id, timeslot_id);
CREATE INDEX IF NOT EXISTS idx_assignment_class_timeslot ON lecture_assignment (class_group_id, timeslot_id);
CREATE INDEX IF NOT EXISTS idx_feedback_teacher_month ON lecture_feedback (teacher_id, lecture_date);
CREATE INDEX IF NOT EXISTS idx_feedback_teacher_subject_month ON lecture_feedback (teacher_id, subject_id, lecture_date);
