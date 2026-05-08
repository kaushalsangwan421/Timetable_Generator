import { useEffect, useMemo, useRef, useState } from "react";

const API_BASE = "/api/v1";
const dayNames = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

const initialTeachers = [
  { id: "t1", name: "Asha Rao", maxWeeklyLoad: 18, skills: "math:9,physics:6,english:5" },
  { id: "t2", name: "Nikhil Shah", maxWeeklyLoad: 18, skills: "math:7,chemistry:9,physics:5" },
  { id: "t3", name: "Meera Iyer", maxWeeklyLoad: 16, skills: "physics:9,lab_phy:8,chemistry:6" },
  { id: "t4", name: "Kabir Khan", maxWeeklyLoad: 14, skills: "english:9,math:5,chemistry:4" },
  { id: "t5", name: "Priya Nair", maxWeeklyLoad: 14, skills: "computer:9,lab_cs:9,math:6" }
];

const initialClasses = [
  {
    id: "c1",
    name: "Class 10 A",
    freeLecturesPerWeek: 2,
    requirements: [
      { subjectId: "math", classesPerWeek: 5, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "physics", classesPerWeek: 4, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "lab_phy", classesPerWeek: 1, lab: true, continuousSlots: 2, maxPerDay: 2 },
      { subjectId: "english", classesPerWeek: 3, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "computer", classesPerWeek: 2, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "lab_cs", classesPerWeek: 1, lab: true, continuousSlots: 2, maxPerDay: 2 }
    ]
  },
  {
    id: "c2",
    name: "Class 10 B",
    freeLecturesPerWeek: 2,
    requirements: [
      { subjectId: "math", classesPerWeek: 5, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "chemistry", classesPerWeek: 4, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "physics", classesPerWeek: 3, lab: false, continuousSlots: 1, maxPerDay: 1 },
      { subjectId: "english", classesPerWeek: 3, lab: false, continuousSlots: 1, maxPerDay: 1 }
    ]
  }
];

function buildSlots(days = 5, periods = 6) {
  return Array.from({ length: days }).flatMap((_, day) =>
    Array.from({ length: periods }).map((__, period) => ({
      id: `d${day + 1}s${period + 1}`,
      dayOfWeek: day + 1,
      indexInDay: period + 1
    }))
  );
}

function parseSkills(value) {
  return value
    .split(",")
    .map((pair) => pair.trim())
    .filter(Boolean)
    .reduce((acc, pair) => {
      const [subject, rating] = pair.split(":").map((part) => part.trim());
      const parsed = Number(rating);
      if (subject && Number.isFinite(parsed)) {
        acc[subject] = Math.max(1, Math.min(10, parsed));
      }
      return acc;
    }, {});
}

function skillText(subjectSkill = {}) {
  return Object.entries(subjectSkill)
    .map(([subject, rating]) => `${subject}:${rating}`)
    .join(",");
}

function emptyRequirement() {
  return { subjectId: "", classesPerWeek: 1, lab: false, continuousSlots: 1, maxPerDay: 1 };
}

function App() {
  const demoLoadedRef = useRef(false);
  const [mode, setMode] = useState("admin");
  const [teachers, setTeachers] = useState(initialTeachers);
  const [classes, setClasses] = useState(initialClasses);
  const [days, setDays] = useState(5);
  const [periods, setPeriods] = useState(6);
  const [candidates, setCandidates] = useState([]);
  const [activeId, setActiveId] = useState("");
  const [activeClassId, setActiveClassId] = useState("c1");
  const [absentTeacherId, setAbsentTeacherId] = useState("t1");
  const [absentTeacherIds, setAbsentTeacherIds] = useState(["t1"]);
  const [monthKey, setMonthKey] = useState(new Date().toISOString().slice(0, 7));
  const [ratingDraft, setRatingDraft] = useState({ teacherId: "t1", subjectId: "math", classId: "c1", rating: 9 });
  const [monthlyRatings, setMonthlyRatings] = useState(null);
  const [payroll, setPayroll] = useState(null);
  const [activity, setActivity] = useState([]);
  const [busy, setBusy] = useState(false);
  const [lastGenerationMs, setLastGenerationMs] = useState(null);
  const [semesterFilter, setSemesterFilter] = useState("all");
  const [sectionFilter, setSectionFilter] = useState("all");
  const [teacherSearch, setTeacherSearch] = useState("");

  const timeslots = useMemo(() => buildSlots(Number(days), Number(periods)), [days, periods]);
  const activeCandidate = candidates.find((candidate) => candidate.id === activeId) || candidates[0];
  const activeClass = classes.find((item) => item.id === activeClassId) || classes[0];
  const classEntries = useMemo(() => classes.map((classGroup, index) => ({
    classGroup,
    index,
    semester: getSemester(classGroup),
    section: getSection(classGroup)
  })), [classes]);
  const visibleClassEntries = useMemo(() => classEntries.filter((entry) =>
    (semesterFilter === "all" || entry.semester === semesterFilter)
    && (sectionFilter === "all" || entry.section === sectionFilter)
  ), [classEntries, semesterFilter, sectionFilter]);
  const semesterOptions = useMemo(() => unique(classEntries.map((entry) => entry.semester).filter(Boolean)), [classEntries]);
  const sectionOptions = useMemo(() => unique(classEntries.map((entry) => entry.section).filter(Boolean)), [classEntries]);
  const filteredTeachers = useMemo(() => {
    const needle = teacherSearch.trim().toLowerCase();
    if (!needle) return teachers;
    return teachers.filter((teacher) =>
      teacher.name.toLowerCase().includes(needle)
      || teacher.id.toLowerCase().includes(needle)
      || teacher.skills.toLowerCase().includes(needle)
    );
  }, [teachers, teacherSearch]);
  const subjectIds = useMemo(() => {
    const set = new Set();
    classes.forEach((classGroup) => classGroup.requirements.forEach((req) => set.add(req.subjectId)));
    teachers.forEach((teacher) => Object.keys(parseSkills(teacher.skills)).forEach((skill) => set.add(skill)));
    return Array.from(set).filter(Boolean).sort();
  }, [classes, teachers]);

  const payload = useMemo(() => ({
    teachers: teachers.map((teacher) => ({
      id: teacher.id.trim(),
      name: teacher.name.trim(),
      maxWeeklyLoad: Number(teacher.maxWeeklyLoad),
      subjectSkill: parseSkills(teacher.skills)
    })),
    classes: classes.map((classGroup) => ({
      ...classGroup,
      freeLecturesPerWeek: Number(classGroup.freeLecturesPerWeek),
      requirements: classGroup.requirements.map((req) => ({
        subjectId: req.subjectId.trim(),
        classesPerWeek: Number(req.classesPerWeek),
        lab: Boolean(req.lab),
        continuousSlots: Number(req.continuousSlots)
          || 1,
        maxPerDay: Number(req.maxPerDay) || (req.lab ? Number(req.continuousSlots) || 1 : 1)
      }))
    })),
    timeslots
  }), [teachers, classes, timeslots]);

  useEffect(() => {
    if (demoLoadedRef.current) {
      return;
    }
    demoLoadedRef.current = true;
    loadBtechDemo();
  }, []);

  async function api(path, options = {}) {
    const response = await fetch(`${API_BASE}${path}`, {
      headers: { "Content-Type": "application/json", ...(options.headers || {}) },
      ...options
    });
    const text = await response.text();
    if (!response.ok) {
      throw new Error(text || `Request failed with status ${response.status}`);
    }
    if (!text) return null;
    const contentType = response.headers.get("content-type") || "";
    if (contentType.includes("application/json")) {
      return JSON.parse(text);
    }
    try {
      return JSON.parse(text);
    } catch {
      return text;
    }
  }

  function log(message) {
    setActivity((items) => [{ id: crypto.randomUUID(), message, at: new Date().toLocaleTimeString() }, ...items].slice(0, 8));
  }

  async function generate() {
    await generateForPayload(payload);
  }

  async function generateForPayload(requestPayload) {
    setBusy(true);
    try {
      const startedAt = performance.now();
      const data = await api("/timetables/generate", { method: "POST", body: JSON.stringify(requestPayload) });
      const elapsedMs = Math.round(performance.now() - startedAt);
      setCandidates(data.candidates || []);
      setActiveId(data.candidates?.[0]?.id || "");
      setLastGenerationMs(elapsedMs);
      log(`Generated ${data.candidates?.length || 0} ranked candidates for ${requestPayload.classes?.length || 0} sections in ${elapsedMs} ms`);
    } catch (error) {
      log(error.message);
    } finally {
      setBusy(false);
    }
  }

  async function substitute() {
    if (!activeCandidate || absentTeacherIds.length === 0) return;
    setBusy(true);
    try {
      const data = await api("/substitutions/absent", {
        method: "POST",
        body: JSON.stringify({
          timetableId: activeCandidate.id,
          absentTeacherId,
          absentTeacherIds,
          teachers: payload.teachers
        })
      });
      const replacement = {
        ...activeCandidate,
        assignments: data.updatedAssignments,
        scheduledLectures: data.updatedAssignments.length
      };
      setCandidates((items) => items.map((item) => item.id === activeCandidate.id ? replacement : item));
      log(data.notes?.[0] || `Handled ${absentTeacherIds.length} absent teacher(s)`);
    } catch (error) {
      log(error.message);
    } finally {
      setBusy(false);
    }
  }

  async function submitRating(override) {
    const ratingToSave = override || ratingDraft;
    setBusy(true);
    try {
      await api("/ratings/lecture", {
        method: "POST",
        body: JSON.stringify({
          ratings: [{
            ...ratingToSave,
            rating: Number(ratingToSave.rating),
            lectureDate: new Date().toISOString().slice(0, 10)
          }]
        })
      });
      setRatingDraft(ratingToSave);
      log(`Saved ${ratingToSave.rating}/10 for ${ratingToSave.teacherId} in ${ratingToSave.subjectId}`);
    } catch (error) {
      log(error.message);
    } finally {
      setBusy(false);
    }
  }

  async function loadMonthly() {
    setBusy(true);
    try {
      const [ratings, payrollData] = await Promise.all([
        api(`/ratings/monthly?monthKey=${encodeURIComponent(monthKey)}`),
        api(`/payroll/monthly?monthKey=${encodeURIComponent(monthKey)}`)
      ]);
      setMonthlyRatings(ratings);
      setPayroll(payrollData);
      log(`Loaded monthly ratings and payroll for ${monthKey}`);
    } catch (error) {
      log(error.message);
    } finally {
      setBusy(false);
    }
  }

  async function loadBtechDemo() {
    setBusy(true);
    try {
      const data = await api("/demo/btech-cse");
      setTeachers(data.teachers.map((teacher) => ({
        id: teacher.id,
        name: teacher.name,
        maxWeeklyLoad: teacher.maxWeeklyLoad,
        skills: skillText(teacher.subjectSkill)
      })));
      setClasses(data.classes);
      const maxDay = Math.max(...data.timeslots.map((slot) => slot.dayOfWeek));
      const maxPeriod = Math.max(...data.timeslots.map((slot) => slot.indexInDay));
      setDays(maxDay);
      setPeriods(maxPeriod);
      setCandidates([]);
      setActiveId("");
      setActiveClassId(data.classes[0]?.id || "");
      setAbsentTeacherIds([]);
      setAbsentTeacherId("");
      setLastGenerationMs(null);
      setSemesterFilter(getSemester(data.classes[0] || {}) || "all");
      setSectionFilter(getSection(data.classes[0] || {}) || "all");
      log(`Loaded BTech CSE demo: ${data.classes.length} sections across ${unique(data.classes.map((classGroup) => getSemester(classGroup)).filter(Boolean)).length} semesters, ${data.teachers.length} teachers`);
      await generateForPayload(data);
    } catch (error) {
      log(error.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main>
      <header className="topbar">
        <div className="brand">
          <img
            alt=""
            src="data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAY0lEQVR4nO3XsQnAMAwFQe5/6ZzKQIUgQdAK3MDzJJbwg6J2uef6tW0B8w2ABgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgIGAgYCBgLGA01qzj0wF/20AAAAAElFTkSuQmCC"
          />
          <div>
            <h1>Timetable Operations</h1>
            <p>Plan weekly schedules, rebalance load, replace absent teachers, and calculate monthly increments.</p>
          </div>
        </div>
        <div className="top-actions">
          <button className="ghost" onClick={loadBtechDemo} disabled={busy}>Load BTech CSE demo</button>
          <button onClick={generate} disabled={busy}>{busy ? "Working..." : "Generate 3 candidates"}</button>
        </div>
      </header>

      <section className="metrics">
        <Metric label="Teachers" value={teachers.length} />
        <Metric label="Sections" value={classes.length} />
        <Metric label="Weekly Slots" value={timeslots.length} />
        <Metric label="Best Score" value={activeCandidate ? Math.round(activeCandidate.score) : "-"} />
        <Metric label="Gen Time" value={lastGenerationMs == null ? "-" : `${lastGenerationMs} ms`} />
      </section>

      <nav className="mode-tabs" aria-label="Portal">
        <button className={mode === "admin" ? "active" : ""} onClick={() => setMode("admin")}>Admin planner</button>
        <button className={mode === "student" ? "active" : ""} onClick={() => setMode("student")}>Student ratings</button>
        <button className={mode === "teacher" ? "active" : ""} onClick={() => setMode("teacher")}>Teacher bonus</button>
      </nav>

      {mode === "admin" && <div className="workspace">
        <section className="editor">
          <DemoExplorer
            classes={classes}
            teachers={teachers}
            subjects={subjectIds}
            semesterOptions={semesterOptions}
            sectionOptions={sectionOptions}
            semesterFilter={semesterFilter}
            setSemesterFilter={setSemesterFilter}
            sectionFilter={sectionFilter}
            setSectionFilter={setSectionFilter}
            visibleCount={visibleClassEntries.length}
            activeClassId={activeClassId}
            setActiveClassId={setActiveClassId}
          />

          <div className="section-heading">
            <h2>Teachers</h2>
            <button className="ghost" onClick={() => setTeachers([...teachers, { id: `t${teachers.length + 1}`, name: "", maxWeeklyLoad: 14, skills: "" }])}>Add teacher</button>
          </div>
          <input className="search-input" placeholder="Search teachers or subjects" value={teacherSearch} onChange={(event) => setTeacherSearch(event.target.value)} />
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>ID</th><th>Name</th><th>Load</th><th>Subject ratings</th><th></th></tr>
              </thead>
              <tbody>
                {filteredTeachers.map((teacher) => {
                  const index = teachers.findIndex((item) => item.id === teacher.id);
                  return (
                  <tr key={teacher.id + index}>
                    <td><input value={teacher.id} onChange={(event) => updateTeacher(index, "id", event.target.value, teachers, setTeachers)} /></td>
                    <td><input value={teacher.name} onChange={(event) => updateTeacher(index, "name", event.target.value, teachers, setTeachers)} /></td>
                    <td><input type="number" min="1" value={teacher.maxWeeklyLoad} onChange={(event) => updateTeacher(index, "maxWeeklyLoad", event.target.value, teachers, setTeachers)} /></td>
                    <td>
                      <SkillEditor
                        value={teacher.skills}
                        subjectOptions={subjectIds}
                        onChange={(value) => updateTeacher(index, "skills", value, teachers, setTeachers)}
                      />
                    </td>
                    <td><button className="icon" onClick={() => setTeachers(teachers.filter((_, i) => i !== index))}>Remove</button></td>
                  </tr>
                );
                })}
              </tbody>
            </table>
          </div>

          <div className="section-heading">
            <h2>Classes</h2>
            <button className="ghost" onClick={() => setClasses([...classes, { id: `c${classes.length + 1}`, name: "", freeLecturesPerWeek: 1, requirements: [emptyRequirement()] }])}>Add class</button>
          </div>
          <p className="filter-note">Showing {visibleClassEntries.length} of {classes.length} sections. Change semester or section above to edit another batch.</p>
          {visibleClassEntries.map(({ classGroup, index: classIndex }) => (
            <div className="class-block" key={classGroup.id + classIndex}>
              <div className="class-row">
                <input value={classGroup.id} onChange={(event) => updateClass(classIndex, "id", event.target.value, classes, setClasses)} />
                <input value={classGroup.name} onChange={(event) => updateClass(classIndex, "name", event.target.value, classes, setClasses)} />
                <label>Free lectures <input type="number" min="0" value={classGroup.freeLecturesPerWeek} onChange={(event) => updateClass(classIndex, "freeLecturesPerWeek", event.target.value, classes, setClasses)} /></label>
                <button className="icon" onClick={() => setClasses(classes.filter((_, i) => i !== classIndex))}>Remove</button>
              </div>
              <div className="requirements">
                {classGroup.requirements.map((req, reqIndex) => (
                  <div className="requirement" key={`${classGroup.id}-${reqIndex}`}>
                    <input placeholder="Subject" value={req.subjectId} onChange={(event) => updateRequirement(classIndex, reqIndex, "subjectId", event.target.value, classes, setClasses)} />
                    <input type="number" min="1" value={req.classesPerWeek} onChange={(event) => updateRequirement(classIndex, reqIndex, "classesPerWeek", event.target.value, classes, setClasses)} />
                    <label><input type="checkbox" checked={req.lab} onChange={(event) => updateRequirement(classIndex, reqIndex, "lab", event.target.checked, classes, setClasses)} /> Lab</label>
                    <label>Continuous <input type="number" min="1" value={req.continuousSlots} onChange={(event) => updateRequirement(classIndex, reqIndex, "continuousSlots", event.target.value, classes, setClasses)} /></label>
                    <label>Max/day <input type="number" min="1" value={req.maxPerDay} onChange={(event) => updateRequirement(classIndex, reqIndex, "maxPerDay", event.target.value, classes, setClasses)} /></label>
                    <button className="icon" onClick={() => removeRequirement(classIndex, reqIndex, classes, setClasses)}>Remove</button>
                  </div>
                ))}
                <button className="ghost" onClick={() => addRequirement(classIndex, classes, setClasses)}>Add subject</button>
              </div>
            </div>
          ))}

          <div className="section-heading">
            <h2>Week Shape</h2>
          </div>
          <div className="week-shape">
            <label>Days <input type="number" min="1" max="7" value={days} onChange={(event) => setDays(event.target.value)} /></label>
            <label>Periods per day <input type="number" min="1" max="12" value={periods} onChange={(event) => setPeriods(event.target.value)} /></label>
          </div>
        </section>

        <aside className="side-panel">
          <h2>Ranked Candidates</h2>
          <div className="candidate-list">
            {candidates.length === 0 && <p className="empty">Generate to compare three schedules.</p>}
            {candidates.map((candidate, index) => (
              <button
                className={`candidate ${candidate.id === activeCandidate?.id ? "selected" : ""}`}
                key={candidate.id}
                onClick={() => setActiveId(candidate.id)}
              >
                <span>Rank {index + 1}</span>
                <strong>{Math.round(candidate.score * 100) / 100}</strong>
                <small>{candidate.scheduledLectures} scheduled, {candidate.unscheduledLectures} open</small>
              </button>
            ))}
          </div>

          <h2>Substitution</h2>
          <div className="control-stack">
            <div className="teacher-checks">
              {filteredTeachers.map((teacher) => (
                <label className="check-row" key={teacher.id}>
                  <input
                    type="checkbox"
                    checked={absentTeacherIds.includes(teacher.id)}
                    onChange={() => toggleAbsentTeacher(teacher.id, absentTeacherIds, setAbsentTeacherIds, setAbsentTeacherId)}
                  />
                  <span>{teacher.name || teacher.id}</span>
                </label>
              ))}
            </div>
            <button onClick={substitute} disabled={!activeCandidate || busy || absentTeacherIds.length === 0}>Handle absences</button>
          </div>

          <h2>Ratings & Payroll</h2>
          <div className="control-stack">
            <select value={ratingDraft.teacherId} onChange={(event) => setRatingDraft({ ...ratingDraft, teacherId: event.target.value })}>
              {teachers.map((teacher) => <option key={teacher.id} value={teacher.id}>{teacher.name || teacher.id}</option>)}
            </select>
            <select value={ratingDraft.subjectId} onChange={(event) => setRatingDraft({ ...ratingDraft, subjectId: event.target.value })}>
              {subjectIds.map((subject) => <option key={subject} value={subject}>{subject}</option>)}
            </select>
            <select value={ratingDraft.classId} onChange={(event) => setRatingDraft({ ...ratingDraft, classId: event.target.value })}>
              {classes.map((classGroup) => <option key={classGroup.id} value={classGroup.id}>{classGroup.name || classGroup.id}</option>)}
            </select>
            <input type="number" min="1" max="10" step="0.5" value={ratingDraft.rating} onChange={(event) => setRatingDraft({ ...ratingDraft, rating: event.target.value })} />
            <button onClick={submitRating} disabled={busy}>Save lecture rating</button>
            <div className="month-row">
              <input type="month" value={monthKey} onChange={(event) => setMonthKey(event.target.value)} />
              <button className="ghost" onClick={loadMonthly} disabled={busy}>Load month</button>
            </div>
          </div>
        </aside>
      </div>}

      {mode === "student" && (
        <StudentPortal
          candidate={activeCandidate}
          classes={classes}
          activeClassId={activeClassId}
          setActiveClassId={setActiveClassId}
          teachers={payload.teachers}
          ratingDraft={ratingDraft}
          setRatingDraft={setRatingDraft}
          submitRating={submitRating}
          busy={busy}
        />
      )}

      {mode === "teacher" && (
        <TeacherPortal
          monthKey={monthKey}
          setMonthKey={setMonthKey}
          loadMonthly={loadMonthly}
          ratings={monthlyRatings}
          payroll={payroll}
          teachers={payload.teachers}
          busy={busy}
        />
      )}

      {mode !== "teacher" && <section className="planner">
        <div className="section-heading">
          <div>
            <h2>Timetable</h2>
            <p>{activeCandidate ? activeCandidate.id : "No candidate selected"}</p>
          </div>
          <select value={activeClassId} onChange={(event) => setActiveClassId(event.target.value)}>
            {classes.map((classGroup) => <option key={classGroup.id} value={classGroup.id}>{classGroup.name || classGroup.id}</option>)}
          </select>
        </div>
        <TimetableGrid candidate={activeCandidate} classGroup={activeClass} days={Number(days)} periods={Number(periods)} teachers={payload.teachers} />
      </section>}

      <section className="insights">
        <div>
          <h2>Activity</h2>
          <div className="feed">
            {activity.length === 0 && <p className="empty">Actions and API responses appear here.</p>}
            {activity.map((item) => <p key={item.id}><span>{item.at}</span>{item.message}</p>)}
          </div>
        </div>
        <MonthlyPanel ratings={monthlyRatings} payroll={payroll} teachers={payload.teachers} />
      </section>
    </main>
  );
}

function Metric({ label, value }) {
  return <div className="metric"><span>{label}</span><strong>{value}</strong></div>;
}

function DemoExplorer({
  classes,
  teachers,
  subjects,
  semesterOptions,
  sectionOptions,
  semesterFilter,
  setSemesterFilter,
  sectionFilter,
  setSectionFilter,
  visibleCount,
  activeClassId,
  setActiveClassId
}) {
  const classChoices = classes.filter((classGroup) =>
    (semesterFilter === "all" || getSemester(classGroup) === semesterFilter)
    && (sectionFilter === "all" || getSection(classGroup) === sectionFilter)
  );
  const selectedClass = classes.find((classGroup) => classGroup.id === activeClassId) || classes[0];
  const semesterCount = semesterOptions.length || 1;

  return (
    <section className="dataset-panel">
      <div className="section-heading">
        <div>
          <h2>Dataset Explorer</h2>
          <p>Use filters to view every semester, section, subject, and teacher without scrolling through the whole dataset.</p>
        </div>
      </div>
      <div className="dataset-stats">
        <Metric label="Semesters" value={semesterCount} />
        <Metric label="Sections" value={classes.length} />
        <Metric label="Subjects" value={subjects.length} />
        <Metric label="Teachers" value={teachers.length} />
      </div>
      <div className="filter-bar">
        <label>Semester
          <select value={semesterFilter} onChange={(event) => setSemesterFilter(event.target.value)}>
            <option value="all">All semesters</option>
            {semesterOptions.map((semester) => <option value={semester} key={semester}>Semester {semester}</option>)}
          </select>
        </label>
        <label>Section
          <select value={sectionFilter} onChange={(event) => setSectionFilter(event.target.value)}>
            <option value="all">All sections</option>
            {sectionOptions.map((section) => <option value={section} key={section}>Section {section}</option>)}
          </select>
        </label>
        <label>Active class
          <select value={selectedClass?.id || ""} onChange={(event) => setActiveClassId(event.target.value)}>
            {classChoices.map((classGroup) => <option value={classGroup.id} key={classGroup.id}>{classGroup.name}</option>)}
          </select>
        </label>
      </div>
      <p className="filter-note">{visibleCount} section editor cards match the current filter. Each semester can contain multiple sections and is generated separately.</p>
      <div className="subject-cloud">
        {subjects.map((subject) => <span key={subject}>{subject.replaceAll("_", " ")}</span>)}
      </div>
    </section>
  );
}

function SkillEditor({ value, subjectOptions, onChange }) {
  const skills = parseSkills(value);
  const [subject, setSubject] = useState(subjectOptions[0] || "");
  const [rating, setRating] = useState(7);

  function write(next) {
    onChange(Object.entries(next).map(([key, score]) => `${key}:${score}`).join(","));
  }

  function addSkill() {
    const trimmed = subject.trim();
    if (!trimmed) return;
    write({ ...skills, [trimmed]: Math.max(1, Math.min(10, Number(rating) || 1)) });
    setSubject("");
    setRating(7);
  }

  function removeSkill(skill) {
    const next = { ...skills };
    delete next[skill];
    write(next);
  }

  return (
    <div className="skill-editor">
      <div className="skill-chips">
        {Object.entries(skills).map(([skill, score]) => (
          <span className="skill-chip" key={skill}>
            {skill}<strong>{score}/10</strong>
            <button type="button" onClick={() => removeSkill(skill)}>x</button>
          </span>
        ))}
        {Object.keys(skills).length === 0 && <span className="empty">No subjects added</span>}
      </div>
      <div className="skill-add">
        <input list="subject-options" placeholder="Subject" value={subject} onChange={(event) => setSubject(event.target.value)} />
        <input type="number" min="1" max="10" value={rating} onChange={(event) => setRating(event.target.value)} />
        <button type="button" className="ghost" onClick={addSkill}>Add</button>
      </div>
      <datalist id="subject-options">
        {subjectOptions.map((item) => <option value={item} key={item} />)}
      </datalist>
    </div>
  );
}

function StudentPortal({ candidate, classes, activeClassId, setActiveClassId, teachers, submitRating, busy }) {
  const [selectedAssignment, setSelectedAssignment] = useState("");
  const [rating, setRating] = useState(9);
  const activeClass = classes.find((item) => item.id === activeClassId) || classes[0];
  const teacherName = new Map(teachers.map((teacher) => [teacher.id, teacher.name]));
  const assignments = (candidate?.assignments || [])
    .filter((assignment) => assignment.classId === activeClass?.id && assignment.teacherId !== "UNASSIGNED")
    .sort((a, b) => a.timeslotId.localeCompare(b.timeslotId));
  const current = assignments.find((assignment) => assignmentKey(assignment) === selectedAssignment) || assignments[0];

  function save() {
    if (!current) return;
    submitRating({
      teacherId: current.teacherId,
      subjectId: current.subjectId,
      classId: current.classId,
      rating
    });
  }

  return (
    <section className="portal">
      <div className="section-heading">
        <div>
          <h2>Student Lecture Rating</h2>
          <p>Select today&apos;s lecture and rate the teacher for that subject.</p>
        </div>
        <select value={activeClassId} onChange={(event) => setActiveClassId(event.target.value)}>
          {classes.map((classGroup) => <option value={classGroup.id} key={classGroup.id}>{classGroup.name || classGroup.id}</option>)}
        </select>
      </div>
      <div className="rating-layout">
        <div className="lecture-list">
          {assignments.length === 0 && <p className="empty">Generate a timetable first, then students can rate lectures here.</p>}
          {assignments.map((assignment) => (
            <button
              className={`lecture-card ${assignmentKey(assignment) === assignmentKey(current) ? "selected" : ""}`}
              key={assignmentKey(assignment)}
              onClick={() => setSelectedAssignment(assignmentKey(assignment))}
            >
              <strong>{assignment.subjectId}</strong>
              <span>{teacherName.get(assignment.teacherId) || assignment.teacherId}</span>
              <small>{assignment.timeslotId} {assignment.lab ? "Lab" : "Lecture"}</small>
            </button>
          ))}
        </div>
        <div className="rating-box">
          <h3>{current ? current.subjectId : "No lecture selected"}</h3>
          <p>{current ? `Teacher: ${teacherName.get(current.teacherId) || current.teacherId}` : "Choose a lecture from the list."}</p>
          <label>Student rating
            <input type="range" min="1" max="10" step="0.5" value={rating} onChange={(event) => setRating(event.target.value)} />
          </label>
          <div className="rating-number">{Number(rating).toFixed(1)}/10</div>
          <button onClick={save} disabled={!current || busy}>Submit rating</button>
        </div>
      </div>
    </section>
  );
}

function TeacherPortal({ monthKey, setMonthKey, loadMonthly, ratings, payroll, teachers, busy }) {
  const rows = teachers.map((teacher) => ({
    ...teacher,
    rating: ratings?.teacherOverall?.[teacher.id],
    extra: payroll?.extraLectures?.[teacher.id] || 0,
    base: payroll?.baseIncrements?.[teacher.id] || 0,
    extraBonus: payroll?.extraLectureIncrements?.[teacher.id] || 0,
    total: payroll?.increments?.[teacher.id] || 0
  }));

  return (
    <section className="portal">
      <div className="section-heading">
        <div>
          <h2>Teacher Monthly Bonus</h2>
          <p>Teachers can see monthly rating, extra lectures covered, and salary increment.</p>
        </div>
        <div className="month-row compact">
          <input type="month" value={monthKey} onChange={(event) => setMonthKey(event.target.value)} />
          <button onClick={loadMonthly} disabled={busy}>Load</button>
        </div>
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Teacher</th>
              <th>Overall rating</th>
              <th>Extra classes</th>
              <th>Rating increment</th>
              <th>Extra bonus</th>
              <th>Total bonus</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.id}>
                <td>{row.name || row.id}</td>
                <td>{row.rating == null ? "No ratings" : `${row.rating.toFixed(2)}/10`}</td>
                <td>{row.extra}</td>
                <td>Rs. {row.base.toFixed(0)}</td>
                <td>Rs. {row.extraBonus.toFixed(0)}</td>
                <td><strong>Rs. {row.total.toFixed(0)}</strong></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function TimetableGrid({ candidate, classGroup, days, periods, teachers }) {
  const assignments = candidate?.assignments || [];
  const bySlot = new Map(assignments.filter((item) => item.classId === classGroup?.id).map((item) => [item.timeslotId, item]));
  const teacherName = new Map(teachers.map((teacher) => [teacher.id, teacher.name]));
  const visibleDays = dayNames.slice(0, Math.max(1, Math.min(dayNames.length, days || 5)));

  return (
    <div className="grid-scroll">
      <table className="planner-grid">
        <thead>
          <tr>
            <th>Day</th>
            {Array.from({ length: periods }).map((_, index) => <th key={index}>P{index + 1}</th>)}
          </tr>
        </thead>
        <tbody>
          {visibleDays.map((day, dayIndex) => (
            <tr key={day}>
              <th>{day}</th>
              {Array.from({ length: periods }).map((_, periodIndex) => {
                const slotId = `d${dayIndex + 1}s${periodIndex + 1}`;
                const assignment = bySlot.get(slotId);
                const subjectLabel = assignment ? buildSubjectAlias(assignment.subjectId) : "";
                const teacherLabel = assignment ? buildTeacherAlias(teacherName.get(assignment.teacherId) || assignment.teacherId) : "";
                const fullTeacherName = assignment ? (teacherName.get(assignment.teacherId) || assignment.teacherId) : "";
                return (
                  <td key={slotId} className={assignment?.lab ? "lab-cell" : assignment ? "" : "free-cell"}>
                    {assignment ? (
                      <>
                        <strong title={assignment.subjectId}>{subjectLabel}</strong>
                        <span title={fullTeacherName}>{teacherLabel}</span>
                        <small>{formatAssignmentType(assignment.assignmentType)}</small>
                      </>
                    ) : <span className="free">FREE</span>}
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function assignmentKey(assignment) {
  if (!assignment) return "";
  return `${assignment.classId}-${assignment.subjectId}-${assignment.teacherId}-${assignment.timeslotId}`;
}

function MonthlyPanel({ ratings, payroll, teachers }) {
  const teacherName = new Map(teachers.map((teacher) => [teacher.id, teacher.name]));
  const rows = Object.entries(ratings?.teacherOverall || {});

  return (
    <div>
      <h2>Monthly Summary</h2>
      <div className="summary-list">
        {rows.length === 0 && <p className="empty">Load a month after saving ratings.</p>}
        {rows.map(([teacherId, rating]) => (
          <div className="summary-row" key={teacherId}>
            <span>{teacherName.get(teacherId) || teacherId}</span>
            <strong>{rating.toFixed(2)}/10</strong>
            <em>Increment Rs. {(payroll?.increments?.[teacherId] || 0).toFixed(0)}</em>
          </div>
        ))}
      </div>
    </div>
  );
}

function updateTeacher(index, key, value, teachers, setTeachers) {
  setTeachers(teachers.map((teacher, i) => i === index ? { ...teacher, [key]: value } : teacher));
}

function toggleAbsentTeacher(teacherId, absentTeacherIds, setAbsentTeacherIds, setAbsentTeacherId) {
  const next = absentTeacherIds.includes(teacherId)
    ? absentTeacherIds.filter((id) => id !== teacherId)
    : [...absentTeacherIds, teacherId];
  setAbsentTeacherIds(next);
  setAbsentTeacherId(next[0] || "");
}

function updateClass(index, key, value, classes, setClasses) {
  setClasses(classes.map((classGroup, i) => i === index ? { ...classGroup, [key]: value } : classGroup));
}

function updateRequirement(classIndex, reqIndex, key, value, classes, setClasses) {
  setClasses(classes.map((classGroup, i) => {
    if (i !== classIndex) return classGroup;
    return {
      ...classGroup,
      requirements: classGroup.requirements.map((req, r) => r === reqIndex ? { ...req, [key]: value } : req)
    };
  }));
}

function addRequirement(classIndex, classes, setClasses) {
  setClasses(classes.map((classGroup, i) => i === classIndex
    ? { ...classGroup, requirements: [...classGroup.requirements, emptyRequirement()] }
    : classGroup
  ));
}

function removeRequirement(classIndex, reqIndex, classes, setClasses) {
  setClasses(classes.map((classGroup, i) => i === classIndex
    ? { ...classGroup, requirements: classGroup.requirements.filter((_, r) => r !== reqIndex) }
    : classGroup
  ));
}

function unique(items) {
  return Array.from(new Set(items)).sort((a, b) => String(a).localeCompare(String(b), undefined, { numeric: true }));
}

function buildSubjectAlias(subjectId) {
  const parts = String(subjectId || "")
    .split(/[_\s-]+/)
    .map((part) => part.trim())
    .filter(Boolean);
  if (parts.length === 0) return "";
  if (parts.length === 1) {
    return parts[0].length <= 8 ? parts[0].toUpperCase() : parts[0].slice(0, 8).toUpperCase();
  }
  return parts.map((part) => part[0]?.toUpperCase() || "").join("").slice(0, 8);
}

function buildTeacherAlias(name) {
  const parts = String(name || "")
    .split(/\s+/)
    .map((part) => part.trim())
    .filter(Boolean);
  if (parts.length === 0) return "";
  if (parts.length === 1) {
    return parts[0].length <= 10 ? parts[0] : parts[0].slice(0, 10);
  }
  return parts.map((part) => part[0]?.toUpperCase() || "").join("").slice(0, 4);
}

function formatAssignmentType(type) {
  const value = String(type || "REGULAR").replaceAll("_", " ").trim();
  return value ? value.toUpperCase() : "REGULAR";
}

function getSemester(classGroup) {
  const id = String(classGroup?.id || "");
  const name = String(classGroup?.name || "");
  const match = id.match(/sem(\d+)/i) || name.match(/Sem\s+(\d+)/i);
  return match?.[1] || "";
}

function getSection(classGroup) {
  const id = String(classGroup?.id || "");
  const name = String(classGroup?.name || "");
  const match = id.match(/sec_([a-z])/i) || name.match(/Section\s+([A-Z])/i);
  return match?.[1]?.toUpperCase() || "";
}

export default App;
