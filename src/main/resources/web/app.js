// TimeLogger Web Edition Controller
(function() {
  // State
  let subjects = [];
  let sessions = [];
  let activeSession = null;
  let resumedSession = null;
  let dailyGoalMinutes = 120;
  let currentTheme = 'LIGHT';
  let studyDayPrefs = {
    studyDayMode: 'CALENDAR',
    bedtime: '03:00',
    wakeTime: '11:00',
    recommendedBoundary: '07:00',
    customBoundary: '07:00',
    effectiveBoundary: '00:00',
    effectiveBoundaryMinutes: 0,
    onboardingCompleted: true
  };
  let lastObservedStudyDate = null;

  // --- Shared Study Day Engine (mirrors Java StudyDayService) ---
  function pad2(n) { return String(n).padStart(2, '0'); }

  function formatLocalDateYmd(d) {
    return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
  }

  function parseYmdToLocalDate(ymd) {
    const parts = ymd.split('-').map(Number);
    return new Date(parts[0], parts[1] - 1, parts[2], 0, 0, 0, 0);
  }

  function addDaysToYmd(ymd, delta) {
    const d = parseYmdToLocalDate(ymd);
    d.setDate(d.getDate() + delta);
    return formatLocalDateYmd(d);
  }

  function parseLocalDateTime(str) {
    if (!str) return null;
    if (str instanceof Date) return str;
    // If string has no timezone offset/Z, parse components directly as local wall time
    if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2})?(\.\d+)?$/.test(str)) {
      const [datePart, timePart] = str.split('T');
      const [y, m, day] = datePart.split('-').map(Number);
      const tParts = timePart.split(':');
      const hr = Number(tParts[0] || 0);
      const min = Number(tParts[1] || 0);
      const sec = Math.floor(Number(tParts[2] || 0));
      return new Date(y, m - 1, day, hr, min, sec, 0);
    }
    return new Date(str);
  }

  function sdTimeToMinutes(hhmm) {
    if (!hhmm || !/^\d{2}:\d{2}$/.test(hhmm)) return 0;
    const [h, m] = hhmm.split(':').map(Number);
    return h * 60 + m;
  }

  function sdMinutesToTime(mins) {
    const norm = ((mins % 1440) + 1440) % 1440;
    return `${pad2(Math.floor(norm / 60))}:${pad2(norm % 60)}`;
  }

  function sdFormatAmPm(hhmm) {
    const mins = sdTimeToMinutes(hhmm);
    const h24 = Math.floor(mins / 60);
    const m = mins % 60;
    const ampm = h24 >= 12 ? 'PM' : 'AM';
    let h12 = h24 % 12;
    if (h12 === 0) h12 = 12;
    return `${pad2(h12)}:${pad2(m)} ${ampm}`;
  }

  function sdRecommendBoundary(bedtime, wakeTime) {
    const bedMin = sdTimeToMinutes(bedtime);
    const wakeMin = sdTimeToMinutes(wakeTime);
    if (bedMin === wakeMin) return null;
    const sleepDuration = (wakeMin - bedMin + 1440) % 1440;
    const boundaryMin = (bedMin + Math.floor(sleepDuration / 2)) % 1440;
    return sdMinutesToTime(boundaryMin);
  }

  function getStudyDateStr(dateObj, boundaryMinutes) {
    const bMin = boundaryMinutes != null ? boundaryMinutes : (studyDayPrefs.effectiveBoundaryMinutes || 0);
    const shifted = new Date(dateObj.getTime() - bMin * 60000);
    return formatLocalDateYmd(shifted);
  }

  function getCurrentStudyDateStr() {
    return getStudyDateStr(new Date(), studyDayPrefs.effectiveBoundaryMinutes || 0);
  }

  function getStudyDayStartDate(studyDateYmd, boundaryMinutes) {
    const d = parseYmdToLocalDate(studyDateYmd);
    const bMin = boundaryMinutes != null ? boundaryMinutes : (studyDayPrefs.effectiveBoundaryMinutes || 0);
    d.setMinutes(bMin);
    return d;
  }

  function getStudyDayEndDate(studyDateYmd, boundaryMinutes) {
    return getStudyDayStartDate(addDaysToYmd(studyDateYmd, 1), boundaryMinutes);
  }

  function distributeProportionallyJS(totalSec, slices, totalWallMs) {
    const n = slices.length;
    const allocated = new Array(n).fill(0);
    if (totalSec <= 0 || totalWallMs <= 0 || n === 0) return allocated;
    const remainders = new Array(n).fill(0);
    let sumFloors = 0;
    for (let i = 0; i < n; i++) {
      const exact = (totalSec * slices[i].wallMs) / totalWallMs;
      const floorVal = Math.floor(exact);
      allocated[i] = floorVal;
      remainders[i] = exact - floorVal;
      sumFloors += floorVal;
    }
    const left = totalSec - sumFloors;
    if (left > 0) {
      const indices = slices.map((_, i) => i);
      indices.sort((a, b) => {
        if (remainders[b] !== remainders[a]) return remainders[b] - remainders[a];
        return a - b;
      });
      for (let k = 0; k < left && k < indices.length; k++) {
        allocated[indices[k]]++;
      }
    }
    return allocated;
  }

  function allocateSessionJS(session, boundaryMinutes) {
    if (!session || !session.startTime) return [];
    const bMin = boundaryMinutes != null ? boundaryMinutes : (studyDayPrefs.effectiveBoundaryMinutes || 0);
    const start = parseLocalDateTime(session.startTime);
    const end = parseLocalDateTime(session.endTime);
    const activeSeconds = Math.max(0, Math.round(session.durationSeconds || 0));
    const questions = Math.max(0, session.questionsSolved || 0);

    if (!end || end.getTime() <= start.getTime()) {
      const sd = getStudyDateStr(start, bMin);
      return [{
        originalSession: session,
        studyDate: sd,
        intervalStart: start,
        intervalEnd: end || start,
        allocatedActiveSeconds: activeSeconds,
        allocatedBreakSeconds: 0,
        attributedQuestionsSolved: questions,
        attributesDiscreteMetrics: true,
        estimated: activeSeconds > 0 && (!end || end.getTime() < start.getTime())
      }];
    }

    const firstDate = getStudyDateStr(start, bMin);
    const lastDate = getStudyDateStr(new Date(end.getTime() - 1), bMin);

    if (firstDate === lastDate) {
      const wallSec = Math.max(0, Math.floor((end.getTime() - start.getTime()) / 1000));
      return [{
        originalSession: session,
        studyDate: firstDate,
        intervalStart: start,
        intervalEnd: end,
        allocatedActiveSeconds: activeSeconds,
        allocatedBreakSeconds: Math.max(0, wallSec - activeSeconds),
        attributedQuestionsSolved: questions,
        attributesDiscreteMetrics: true,
        estimated: false
      }];
    }

    const slices = [];
    let cursor = firstDate;
    while (cursor <= lastDate) {
      const dayStart = getStudyDayStartDate(cursor, bMin);
      const dayEnd = getStudyDayEndDate(cursor, bMin);
      const sliceStart = start > dayStart ? start : dayStart;
      const sliceEnd = end < dayEnd ? end : dayEnd;
      const wallMs = sliceEnd.getTime() - sliceStart.getTime();
      if (wallMs > 0) {
        slices.push({ studyDate: cursor, start: sliceStart, end: sliceEnd, wallMs });
      }
      cursor = addDaysToYmd(cursor, 1);
    }

    if (slices.length === 0) {
      return [{
        originalSession: session,
        studyDate: firstDate,
        intervalStart: start,
        intervalEnd: end,
        allocatedActiveSeconds: activeSeconds,
        allocatedBreakSeconds: 0,
        attributedQuestionsSolved: questions,
        attributesDiscreteMetrics: true,
        estimated: true
      }];
    }

    const totalWallMs = slices.reduce((acc, sl) => acc + sl.wallMs, 0);
    const totalWallSec = Math.max(0, Math.floor(totalWallMs / 1000));
    const totalBreakSec = Math.max(0, totalWallSec - activeSeconds);

    const allocActive = distributeProportionallyJS(activeSeconds, slices, totalWallMs);
    const allocBreak = distributeProportionallyJS(totalBreakSec, slices, totalWallMs);

    return slices.map((sl, idx) => {
      const isFinal = (idx === slices.length - 1);
      return {
        originalSession: session,
        studyDate: sl.studyDate,
        intervalStart: sl.start,
        intervalEnd: sl.end,
        allocatedActiveSeconds: allocActive[idx],
        allocatedBreakSeconds: allocBreak[idx],
        attributedQuestionsSolved: isFinal ? questions : 0,
        attributesDiscreteMetrics: isFinal,
        estimated: true
      };
    });
  }

  function resolveStudyDayRangeJS(period) {
    const today = getCurrentStudyDateStr();
    const todayDate = parseYmdToLocalDate(today);
    switch (period) {
      case "Today": return { allTime: false, start: today, end: today };
      case "Yesterday": {
        const yest = addDaysToYmd(today, -1);
        return { allTime: false, start: yest, end: yest };
      }
      case "This Week": {
        const dow = todayDate.getDay();
        const diff = (dow === 0 ? -6 : 1) - dow;
        return { allTime: false, start: addDaysToYmd(today, diff), end: today };
      }
      case "Last 7 Days":
        return { allTime: false, start: addDaysToYmd(today, -6), end: today };
      case "This Month": {
        const first = `${todayDate.getFullYear()}-${pad2(todayDate.getMonth() + 1)}-01`;
        return { allTime: false, start: first, end: today };
      }
      case "Last 30 Days":
        return { allTime: false, start: addDaysToYmd(today, -29), end: today };
      case "All Time":
      default:
        return { allTime: true, start: null, end: null };
    }
  }

  function allocateSessionsForPeriodJS(sessionList, period) {
    const range = resolveStudyDayRangeJS(period);
    const bMin = studyDayPrefs.effectiveBoundaryMinutes || 0;
    const out = [];
    (sessionList || []).forEach(s => {
      allocateSessionJS(s, bMin).forEach(alloc => {
        if (range.allTime || (alloc.studyDate >= range.start && alloc.studyDate <= range.end)) {
          out.push(alloc);
        }
      });
    });
    return out;
  }

  // Stopwatch state
  let swRunning = false;
  let swStarted = false;
  let swElapsedSec = 0;
  let swStartTime = null;
  let swInterval = null;
  let swPauses = 0;

  // Timer state
  let timerRunning = false;
  let timerStarted = false;
  let timerTotalSec = 0;
  let timerRemainingSec = 0;
  let timerStartTime = null;
  let timerInterval = null;
  let timerPauses = 0;

  // Pending log action
  let pendingLogAction = null;

  // DOM Elements
  const tabs = document.querySelectorAll('.tab-btn');
  const tabPanes = document.querySelectorAll('.tab-pane');
  const themeSelect = document.getElementById('themeSelect');
  const goalText = document.getElementById('goalText');
  const goalProgressFill = document.getElementById('goalProgressFill');

  // Stopwatch elements
  const swClock = document.getElementById('stopwatchClock');
  const swSubjectDisplay = document.getElementById('stopwatchSubjectDisplay');
  const swTargetCountdown = document.getElementById('swTargetCountdown');
  const swSubject = document.getElementById('swSubject');
  const swActivityType = document.getElementById('swActivityType');
  const swGeneralGroup = document.getElementById('swGeneralGroup');
  const swQuestionsGroup = document.getElementById('swQuestionsGroup');
  const swLectureGroup = document.getElementById('swLectureGroup');
  const swRevisionGroup = document.getElementById('swRevisionGroup');
  const swTestGroup = document.getElementById('swTestGroup');
  const swActivityDetail = document.getElementById('swActivityDetail');
  const swQuestionType = document.getElementById('swQuestionType');
  const swQuestionTopic = document.getElementById('swQuestionTopic');
  const swLectureChapter = document.getElementById('swLectureChapter');
  const swLectureNum = document.getElementById('swLectureNum');
  const swRevisionTopic = document.getElementById('swRevisionTopic');
  const swTestType = document.getElementById('swTestType');
  const swTestName = document.getElementById('swTestName');
  const swTestNameGroup = document.getElementById('swTestNameGroup');
  const swSubjectLabel = document.getElementById('swSubjectLabel');
  const swMultiSubjectPicker = document.getElementById('swMultiSubjectPicker');
  const btnSwMultiSubject = document.getElementById('btnSwMultiSubject');
  const swMultiSubjectDropdown = document.getElementById('swMultiSubjectDropdown');
  const swMultiSubjectList = document.getElementById('swMultiSubjectList');
  const btnSwMultiSelectAll = document.getElementById('btnSwMultiSelectAll');
  const btnSwMultiClear = document.getElementById('btnSwMultiClear');
  let selectedMultiSubjects = new Set();

  const btnSwStart = document.getElementById('btnSwStart');
  const btnSwPause = document.getElementById('btnSwPause');
  const btnSwStop = document.getElementById('btnSwStop');
  const btnSwReset = document.getElementById('btnSwReset');

  // Timer elements
  const timerClock = document.getElementById('timerClock');
  const timerSubjectDisplay = document.getElementById('timerSubjectDisplay');
  const timerSubject = document.getElementById('timerSubject');
  const timerHours = document.getElementById('timerHours');
  const timerMinutes = document.getElementById('timerMinutes');
  const timerSeconds = document.getElementById('timerSeconds');
  const timerInputsGroup = document.getElementById('timerInputsGroup');

  const btnTimerStart = document.getElementById('btnTimerStart');
  const btnTimerPause = document.getElementById('btnTimerPause');
  const btnTimerStop = document.getElementById('btnTimerStop');
  const btnTimerReset = document.getElementById('btnTimerReset');

  // Logs elements
  const logsTableBody = document.getElementById('logsTableBody');
  const logsTableFooter = document.getElementById('logsTableFooter');
  const logsSearch = document.getElementById('logsSearch');
  const logsSubjectFilter = document.getElementById('logsSubjectFilter');
  const logsModeFilter = document.getElementById('logsModeFilter');
  const logsDateFilter = document.getElementById('logsDateFilter');

  // Analysis elements
  const analysisPeriodSelect = document.getElementById('analysisPeriodSelect');
  const btnRefreshAnalysis = document.getElementById('btnRefreshAnalysis');
  const analysisSessionTypeFilter = document.getElementById('analysisSessionTypeFilter');
  const analysisActivitySubjectFilter = document.getElementById('analysisActivitySubjectFilter');
  const analysisRevisionSubjectFilter = document.getElementById('analysisRevisionSubjectFilter');
  const analysisQuestionsSubjectFilter = document.getElementById('analysisQuestionsSubjectFilter');
  const analysisQuestionsTopicFilter = document.getElementById('analysisQuestionsTopicFilter');
  const analysisTestSubjectFilter = document.getElementById('analysisTestSubjectFilter');
  const analysisTestTypeFilter = document.getElementById('analysisTestTypeFilter');
  const analysisTestTopicFilter = document.getElementById('analysisTestTopicFilter');

  // Drilldown Modal
  const drilldownSessionsModal = document.getElementById('drilldownSessionsModal');
  const drilldownModalTitle = document.getElementById('drilldownModalTitle');
  const drilldownModalCount = document.getElementById('drilldownModalCount');
  const drilldownSessionsBody = document.getElementById('drilldownSessionsBody');
  const btnCloseDrilldownModal = document.getElementById('btnCloseDrilldownModal');
  const btnDismissDrilldownModal = document.getElementById('btnDismissDrilldownModal');

  // Modals
  const recoveryModal = document.getElementById('recoveryModal');
  const recoveryDetails = document.getElementById('recoveryDetails');
  const btnResumeRecovered = document.getElementById('btnResumeRecovered');
  const btnSaveRecovered = document.getElementById('btnSaveRecovered');
  const btnDiscardRecovered = document.getElementById('btnDiscardRecovered');

  const questionsPromptModal = document.getElementById('questionsPromptModal');
  const questionsSolvedCountInput = document.getElementById('questionsSolvedCountInput');
  const btnConfirmQuestions = document.getElementById('btnConfirmQuestions');
  const btnSkipQuestions = document.getElementById('btnSkipQuestions');
  const testPromptModal = document.getElementById('testPromptModal');
  const testAskedCountInput = document.getElementById('testAskedCountInput');
  const testAttemptedCountInput = document.getElementById('testAttemptedCountInput');
  const testCorrectCountInput = document.getElementById('testCorrectCountInput');
  const testTotalMarksInput = document.getElementById('testTotalMarksInput');
  const testObtainedMarksInput = document.getElementById('testObtainedMarksInput');
  const testNegativeMarksInput = document.getElementById('testNegativeMarksInput');
  const btnConfirmTest = document.getElementById('btnConfirmTest');
  const btnSkipTest = document.getElementById('btnSkipTest');

  // Init
  window.addEventListener('DOMContentLoaded', () => {
    initTabs();
    initTheme();
    loadAllData();
    initHeartbeat();
    initControls();
    initCalculator();
    initLogsActions();
    initShortcuts();
    initGoalModal();
    initAiCoach();
    initReminders();
  });

  // --- Tab Navigation ---
  function initTabs() {
    tabs.forEach(btn => {
      btn.addEventListener('click', () => {
        tabs.forEach(b => b.classList.remove('active'));
        tabPanes.forEach(p => p.classList.remove('active'));
        btn.classList.add('active');
        const target = document.getElementById('tab-' + btn.dataset.tab);
        if (target) target.classList.add('active');

        if (btn.dataset.tab === 'analysis') renderAnalysis();
        if (btn.dataset.tab === 'insights') renderInsights();
        if (btn.dataset.tab === 'reminders') loadReminders();
        if (btn.dataset.tab === 'ai') loadAiChat();
      });
    });
  }

  // --- Themes ---
  function initTheme() {
    themeSelect.addEventListener('change', () => {
      applyTheme(themeSelect.value);
      fetch('/api/theme', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({theme: themeSelect.value})
      });
    });
  }

  function applyTheme(theme) {
    currentTheme = theme;
    document.body.className = '';
    if (theme === 'DARK') document.body.classList.add('theme-dark');
    else if (theme === 'HIGH_CONTRAST') document.body.classList.add('theme-hc');
    else document.body.classList.add('theme-light');
    themeSelect.value = theme;
  }

  // --- Data Loading ---
  async function loadAllData() {
    try {
      const [subRes, sessRes, goalRes, themeRes, settRes, actRes] = await Promise.all([
        fetch('/api/subjects'),
        fetch('/api/sessions'),
        fetch('/api/goal'),
        fetch('/api/theme'),
        fetch('/api/settings'),
        fetch('/api/active-session')
      ]);

      subjects = await subRes.json();
      sessions = await sessRes.json();
      const goalData = await goalRes.json();
      dailyGoalMinutes = goalData.dailyGoalMinutes || 120;
      const themeData = await themeRes.json();
      applyTheme(themeData.theme || 'LIGHT');
      const settData = await settRes.json();
      document.getElementById('chkNotifications').checked = settData.notificationsEnabled;
      document.getElementById('chkBreakReminders').checked = settData.breakRemindersEnabled;
      document.getElementById('chkRememberBrowser').checked = (settData.preferredLaunchMode === 'BROWSER');
      applyStudyDaySettingsFromServer(settData);

      populateSubjectDropdowns();
      renderSubjectsList();
      renderLogs();
      updateGoalWidget();
      updateTargetCountdown();
      setInterval(updateTargetCountdown, 1000);

      lastObservedStudyDate = getCurrentStudyDateStr();
      setInterval(() => {
        const curSd = getCurrentStudyDateStr();
        if (lastObservedStudyDate && curSd !== lastObservedStudyDate) {
          lastObservedStudyDate = curSd;
          updateGoalWidget();
          renderLogs();
          if (document.getElementById('tab-analysis').classList.contains('active')) renderAnalysis();
        }
      }, 15000);
      document.addEventListener('visibilitychange', () => {
        if (!document.hidden) {
          updateGoalWidget();
          renderLogs();
          if (document.getElementById('tab-analysis').classList.contains('active')) renderAnalysis();
        }
      });

      initStudyDayPreferencesUI();
      maybeShowStudyDayOnboarding(settData);

      // Check Active Session Recovery
      const actData = await actRes.json();
      if (actData && actData.elapsedSeconds > 0) {
        promptRecovery(actData);
      }
    } catch (e) {
      console.error("Failed to load initial data", e);
    }
  }

  function populateSubjectDropdowns() {
    const fills = [swSubject, timerSubject, logsSubjectFilter, analysisActivitySubjectFilter, analysisRevisionSubjectFilter, analysisQuestionsSubjectFilter, analysisTestSubjectFilter];
    fills.forEach(sel => {
      if (!sel) return;
      const current = sel.value;
      sel.innerHTML = '';
      if (sel === logsSubjectFilter || sel === analysisActivitySubjectFilter || sel === analysisRevisionSubjectFilter || sel === analysisQuestionsSubjectFilter || sel === analysisTestSubjectFilter) {
        sel.innerHTML = '<option value="All Subjects">All Subjects</option>';
      }
      subjects.forEach(s => {
        const opt = document.createElement('option');
        opt.value = s;
        opt.textContent = s;
        sel.appendChild(opt);
      });
      if (current && (current === 'All Subjects' || subjects.includes(current))) {
        sel.value = current;
      }
    });

    if (swSubject.value) {
      swSubjectDisplay.textContent = 'Subject: ' + getEffectiveSwSubject();
      loadQuestionTopics(swQuestionType.value, swSubject.value);
      updateStopwatchDetailSuggestions();
    }
    if (timerSubject.value) {
      timerSubjectDisplay.textContent = 'Subject: ' + timerSubject.value;
    }
    renderSwMultiSubjectList();
  }

  function isMultiSubjectTestModeJS() {
    if (!swActivityType || swActivityType.value !== 'Test') return false;
    const tType = swTestType ? swTestType.value : '';
    return tType === 'Multi-Subject Test' || tType === 'Full-Length Mock';
  }

  function isSubjectWiseTestModeJS() {
    return swActivityType && swActivityType.value === 'Test' && swTestType && swTestType.value === 'Subject-wise Test';
  }

  function getEffectiveSwSubject() {
    if (isMultiSubjectTestModeJS()) {
      const selected = subjects.filter(s => selectedMultiSubjects.has(s));
      if (selected.length === 0) return '';
      if (subjects.length > 1 && selected.length === subjects.length) return 'All Subjects';
      return selected.join(', ');
    }
    return swSubject ? swSubject.value : '';
  }

  function getEffectiveSwTestTopics() {
    if (isSubjectWiseTestModeJS()) return '';
    return swTestName ? swTestName.value.trim() : '';
  }

  function updateSwMultiSubjectButtonText() {
    if (!btnSwMultiSubject) return;
    const selected = subjects.filter(s => selectedMultiSubjects.has(s));
    if (selected.length === 0) {
      btnSwMultiSubject.textContent = 'Select Subjects...';
    } else if (subjects.length > 1 && selected.length === subjects.length) {
      btnSwMultiSubject.textContent = `All Subjects (${subjects.length})`;
    } else if (selected.length <= 2) {
      btnSwMultiSubject.textContent = selected.join(', ');
    } else {
      btnSwMultiSubject.textContent = `${selected[0]} +${selected.length - 1} more`;
    }
    if (swSubjectDisplay) {
      const eff = getEffectiveSwSubject();
      swSubjectDisplay.textContent = 'Subject: ' + (eff || '-');
    }
  }

  function renderSwMultiSubjectList() {
    if (!swMultiSubjectList) return;
    swMultiSubjectList.innerHTML = '';
    subjects.forEach(s => {
      const lbl = document.createElement('label');
      const cb = document.createElement('input');
      cb.type = 'checkbox';
      cb.checked = selectedMultiSubjects.has(s);
      cb.addEventListener('change', () => {
        if (cb.checked) selectedMultiSubjects.add(s);
        else selectedMultiSubjects.delete(s);
        updateSwMultiSubjectButtonText();
      });
      lbl.appendChild(cb);
      lbl.appendChild(document.createTextNode(s));
      swMultiSubjectList.appendChild(lbl);
    });
    updateSwMultiSubjectButtonText();
  }

  function setSwMultiSubjectsFromString(subjectStr) {
    selectedMultiSubjects.clear();
    if (!subjectStr) return;
    if (subjectStr.trim().toLowerCase() === 'all subjects') {
      subjects.forEach(s => selectedMultiSubjects.add(s));
    } else {
      subjectStr.split(',').forEach(part => {
        const t = part.trim().toLowerCase();
        const match = subjects.find(s => s.toLowerCase() === t);
        if (match) selectedMultiSubjects.add(match);
      });
    }
    renderSwMultiSubjectList();
  }

  function updateSwTestFieldVisibility() {
    const isSubjectWise = isSubjectWiseTestModeJS();
    const isMulti = isMultiSubjectTestModeJS();
    if (swTestNameGroup) {
      swTestNameGroup.classList.toggle('hidden', isSubjectWise);
    }
    if (isMulti) {
      if (swTestType && swTestType.value === 'Full-Length Mock' && selectedMultiSubjects.size === 0) {
        subjects.forEach(s => selectedMultiSubjects.add(s));
        renderSwMultiSubjectList();
      }
      if (swSubjectLabel) swSubjectLabel.textContent = 'Subjects';
      if (swSubject) swSubject.classList.add('hidden');
      if (swMultiSubjectPicker) swMultiSubjectPicker.classList.remove('hidden');
      updateSwMultiSubjectButtonText();
    } else {
      if (swSubjectLabel) swSubjectLabel.textContent = 'Subject';
      if (swSubject) swSubject.classList.remove('hidden');
      if (swMultiSubjectPicker) swMultiSubjectPicker.classList.add('hidden');
      if (swMultiSubjectDropdown) swMultiSubjectDropdown.classList.add('hidden');
      if (swSubjectDisplay && swSubject) {
        swSubjectDisplay.textContent = 'Subject: ' + (swSubject.value || '-');
      }
    }
  }

  function updateTargetCountdown() {
    if (!swTargetCountdown) return;
    const now = new Date();
    const target2026 = new Date(2026, 1, 6, 0, 0, 0); // Feb 6, 2026
    const target2027 = new Date(2027, 1, 6, 0, 0, 0); // Feb 6, 2027
    const target = now > target2026 ? target2027 : target2026;

    const diffMs = Math.max(0, target.getTime() - now.getTime());
    const totalSec = Math.floor(diffMs / 1000);

    const days = Math.floor(totalSec / 86400);
    const hours = Math.floor((totalSec % 86400) / 3600);
    const mins = Math.floor((totalSec % 3600) / 60);
    const secs = totalSec % 60;

    const formattedTarget = target.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
    swTargetCountdown.textContent = `🎯 ${days}d ${hours}h ${mins}m ${secs}s left for ${formattedTarget}`;
  }

  function updateStopwatchDetailSuggestions() {
    const list = document.getElementById('swDetailSuggestions');
    if (!list) return;
    list.innerHTML = '';
    const currentSub = swSubject.value;
    const pastDescs = new Set();
    sessions.forEach(s => {
      if (s.subject === currentSub && s.description) {
        if (!s.description.startsWith('Lecture: ') && !s.description.startsWith('Revision: ') && !s.description.startsWith('Questions: ') && s.description !== 'Timer Session') {
          pastDescs.add(s.description);
        }
      }
    });
    pastDescs.forEach(d => {
      const opt = document.createElement('option');
      opt.value = d;
      list.appendChild(opt);
    });
  }

  async function loadQuestionTopics(type, subject) {
    if (!type || !subject) return;
    try {
      const res = await fetch(`/api/question-topics?type=${encodeURIComponent(type)}&subject=${encodeURIComponent(subject)}`);
      const data = await res.json();
      swQuestionTopic.innerHTML = '';
      data.topics.forEach(t => {
        const opt = document.createElement('option');
        opt.value = t;
        opt.textContent = t;
        swQuestionTopic.appendChild(opt);
      });
      const addOpt = document.createElement('option');
      addOpt.value = '__ADD_NEW__';
      addOpt.textContent = '[Add Custom...]';
      swQuestionTopic.appendChild(addOpt);

      if (data.lastDesc && data.topics.includes(data.lastDesc)) {
        swQuestionTopic.value = data.lastDesc;
      }
    } catch (e) {
      console.error(e);
    }
  }

  async function loadRevisionTopics(subject) {
    if (!subject) return;
    try {
      const res = await fetch(`/api/revision-topics?subject=${encodeURIComponent(subject)}`);
      const data = await res.json();
      swRevisionTopic.innerHTML = '';
      data.topics.forEach(t => {
        const opt = document.createElement('option');
        opt.value = t;
        opt.textContent = t;
        swRevisionTopic.appendChild(opt);
      });
      const addOpt = document.createElement('option');
      addOpt.value = '__ADD_NEW__';
      addOpt.textContent = '[Add Custom...]';
      swRevisionTopic.appendChild(addOpt);

      if (data.lastTopic && data.topics.includes(data.lastTopic)) {
        swRevisionTopic.value = data.lastTopic;
      }
    } catch (e) {
      console.error(e);
    }
  }

  function autoPopulateLectureForChapter(chapterText) {
    if (swStarted) return;
    const chInput = (chapterText || '').trim();
    if (!chInput) return;
    const subject = swSubject ? swSubject.value : '';
    if (!subject) return;

    for (let i = sessions.length - 1; i >= 0; i--) {
      const s = sessions[i];
      if (s.subject && s.subject.toLowerCase() === subject.toLowerCase()) {
        const desc = s.description || '';
        if (desc.startsWith('Lecture: ')) {
          const content = desc.substring('Lecture: '.length);
          const commaIdx = content.indexOf(',');
          let ch = '', lec = '';
          if (commaIdx !== -1) {
            const chPart = content.substring(0, commaIdx).trim();
            const lecPart = content.substring(commaIdx + 1).trim();
            if (chPart.startsWith('Ch ')) ch = chPart.substring(3).trim();
            if (lecPart.startsWith('Lec ')) lec = lecPart.substring(4).trim();
          }
          if (ch.toLowerCase() === chInput.toLowerCase()) {
            let nextLec = '1';
            if (lec && /^\d+$/.test(lec)) {
              nextLec = String(parseInt(lec, 10) + 1);
            } else if (lec) {
              nextLec = lec;
            }
            if (swLectureNum) swLectureNum.value = nextLec;
            return;
          }
        }
      }
    }
    if (swLectureNum) swLectureNum.value = '1';
  }

  function autoPopulateNextLecture() {
    if (swStarted) return;
    const subject = swSubject ? swSubject.value : '';
    if (!subject) {
      if (swLectureChapter) swLectureChapter.value = '';
      if (swLectureNum) swLectureNum.value = '';
      return;
    }
    for (let i = sessions.length - 1; i >= 0; i--) {
      const s = sessions[i];
      if (s.subject && s.subject.toLowerCase() === subject.toLowerCase()) {
        const desc = s.description || '';
        if (desc.startsWith('Lecture: ')) {
          const content = desc.substring('Lecture: '.length);
          const commaIdx = content.indexOf(',');
          let ch = '', lec = '';
          if (commaIdx !== -1) {
            const chPart = content.substring(0, commaIdx).trim();
            const lecPart = content.substring(commaIdx + 1).trim();
            if (chPart.startsWith('Ch ')) ch = chPart.substring(3).trim();
            if (lecPart.startsWith('Lec ')) lec = lecPart.substring(4).trim();
          }
          let nextLec = lec;
          if (lec && /^\d+$/.test(lec)) {
            nextLec = String(parseInt(lec, 10) + 1);
          } else if (!lec) {
            nextLec = '1';
          }
          if (swLectureChapter) swLectureChapter.value = ch || '1';
          if (swLectureNum) swLectureNum.value = nextLec;
          return;
        }
      }
    }
    if (swLectureChapter) swLectureChapter.value = '1';
    if (swLectureNum) swLectureNum.value = '1';
  }

  // --- Controls & Activity Type Switching ---
  function initControls() {
    swSubject.addEventListener('change', () => {
      swSubjectDisplay.textContent = 'Subject: ' + swSubject.value;
      loadQuestionTopics(swQuestionType.value, swSubject.value);
      loadRevisionTopics(swSubject.value);
      if (swActivityType && swActivityType.value === 'Lecture') {
        autoPopulateNextLecture();
      }
      updateStopwatchDetailSuggestions();
    });

    if (swLectureChapter) {
      swLectureChapter.addEventListener('input', () => {
        if (swActivityType && swActivityType.value === 'Lecture') {
          autoPopulateLectureForChapter(swLectureChapter.value);
        }
      });
    }

    timerSubject.addEventListener('change', () => {
      timerSubjectDisplay.textContent = 'Subject: ' + timerSubject.value;
    });

    swActivityType.addEventListener('change', () => {
      const val = swActivityType.value;
      swGeneralGroup.classList.add('hidden');
      swQuestionsGroup.classList.add('hidden');
      swLectureGroup.classList.add('hidden');
      swRevisionGroup.classList.add('hidden');
      if (swTestGroup) swTestGroup.classList.add('hidden');

      if (val === 'Questions') {
        swQuestionsGroup.classList.remove('hidden');
        loadQuestionTopics(swQuestionType.value, swSubject.value);
      } else if (val === 'Lecture') {
        swLectureGroup.classList.remove('hidden');
        autoPopulateNextLecture();
      } else if (val === 'Revision') {
        swRevisionGroup.classList.remove('hidden');
        loadRevisionTopics(swSubject.value);
      } else if (val === 'Test') {
        if (swTestGroup) swTestGroup.classList.remove('hidden');
      } else {
        swGeneralGroup.classList.remove('hidden');
      }
      updateSwTestFieldVisibility();
    });

    if (swTestType) {
      swTestType.addEventListener('change', updateSwTestFieldVisibility);
    }
    if (btnSwMultiSubject && swMultiSubjectDropdown) {
      btnSwMultiSubject.addEventListener('click', (e) => {
        e.stopPropagation();
        if (!btnSwMultiSubject.disabled) {
          swMultiSubjectDropdown.classList.toggle('hidden');
        }
      });
      document.addEventListener('click', (e) => {
        if (swMultiSubjectPicker && !swMultiSubjectPicker.contains(e.target)) {
          swMultiSubjectDropdown.classList.add('hidden');
        }
      });
    }
    if (btnSwMultiSelectAll) {
      btnSwMultiSelectAll.addEventListener('click', () => {
        subjects.forEach(s => selectedMultiSubjects.add(s));
        renderSwMultiSubjectList();
      });
    }
    if (btnSwMultiClear) {
      btnSwMultiClear.addEventListener('click', () => {
        selectedMultiSubjects.clear();
        renderSwMultiSubjectList();
      });
    }

    swQuestionType.addEventListener('change', () => {
      loadQuestionTopics(swQuestionType.value, swSubject.value);
    });

    swQuestionTopic.addEventListener('change', () => {
      if (swQuestionTopic.value === '__ADD_NEW__') {
        const newTopic = prompt("Enter new topic/source name:");
        if (newTopic && newTopic.trim()) {
          const val = newTopic.trim();
          fetch('/api/question-topics', {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({type: swQuestionType.value, subject: swSubject.value, topic: val})
          }).then(() => loadQuestionTopics(swQuestionType.value, swSubject.value));
        } else {
          swQuestionTopic.selectedIndex = 0;
        }
      }
    });

    swRevisionTopic.addEventListener('change', () => {
      if (swRevisionTopic.value === '__ADD_NEW__') {
        const newTopic = prompt("Enter new revision topic name:");
        if (newTopic && newTopic.trim()) {
          const val = newTopic.trim();
          fetch('/api/revision-topics', {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({subject: swSubject.value, topic: val})
          }).then(() => loadRevisionTopics(swSubject.value));
        } else {
          swRevisionTopic.selectedIndex = 0;
        }
      }
    });

    // Stopwatch Buttons
    btnSwStart.addEventListener('click', startStopwatch);
    btnSwPause.addEventListener('click', togglePauseStopwatch);
    btnSwStop.addEventListener('click', stopStopwatch);
    btnSwReset.addEventListener('click', resetStopwatch);

    // Timer Buttons
    btnTimerStart.addEventListener('click', startTimer);
    btnTimerPause.addEventListener('click', togglePauseTimer);
    btnTimerStop.addEventListener('click', stopTimer);
    btnTimerReset.addEventListener('click', resetTimer);

    // Logs Filters
    logsSearch.addEventListener('input', renderLogs);
    logsSubjectFilter.addEventListener('change', renderLogs);
    logsModeFilter.addEventListener('change', renderLogs);
    logsDateFilter.addEventListener('change', renderLogs);

    // Exports
    document.getElementById('btnExportWeekly').addEventListener('click', () => {
      window.location.href = '/api/export?period=weekly';
    });
    document.getElementById('btnExportMonthly').addEventListener('click', () => {
      window.location.href = '/api/export?period=monthly';
    });

    // Desktop & Exit switches
    document.getElementById('btnSwitchDesktop').addEventListener('click', () => {
      if (confirm("Switch to the Desktop application window?")) {
        fetch('/api/switch-mode', {method: 'POST'});
      }
    });

    document.getElementById('btnExitApp').addEventListener('click', () => {
      const active = swStarted || timerStarted;
      const msg = active
        ? "A study session is currently in progress. Do you really want to close TimeLogger?\n(Your session will be safely preserved for recovery)"
        : "Do you really want to close TimeLogger?";
      if (confirm(msg)) {
        persistActiveSession().then(() => {
          fetch('/api/exit', {method: 'POST'});
          document.body.innerHTML = '<div style="display:flex;height:100vh;align-items:center;justify-content:center;font-family:sans-serif;flex-direction:column;"><h2>TimeLogger closed.</h2><p>You can safely close this browser tab.</p></div>';
        });
      }
    });

    // Settings checkboxes
    document.getElementById('chkNotifications').addEventListener('change', (e) => {
      fetch('/api/settings', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({notificationsEnabled: String(e.target.checked)})
      });
    });
    document.getElementById('chkBreakReminders').addEventListener('change', (e) => {
      fetch('/api/settings', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({breakRemindersEnabled: String(e.target.checked)})
      });
    });
    document.getElementById('chkRememberBrowser').addEventListener('change', (e) => {
      fetch('/api/settings', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({preferredLaunchMode: e.target.checked ? 'BROWSER' : ''})
      });
    });

    // Analysis Filters & Refresh
    if (analysisPeriodSelect) analysisPeriodSelect.addEventListener('change', renderAnalysis);
    if (btnRefreshAnalysis) btnRefreshAnalysis.addEventListener('click', renderAnalysis);
    if (analysisSessionTypeFilter) analysisSessionTypeFilter.addEventListener('change', renderAnalysis);
    if (analysisActivitySubjectFilter) analysisActivitySubjectFilter.addEventListener('change', renderAnalysis);
    if (analysisRevisionSubjectFilter) analysisRevisionSubjectFilter.addEventListener('change', renderAnalysis);
    if (analysisQuestionsSubjectFilter) analysisQuestionsSubjectFilter.addEventListener('change', renderAnalysis);
    if (analysisQuestionsTopicFilter) analysisQuestionsTopicFilter.addEventListener('change', renderAnalysis);
    if (analysisTestSubjectFilter) analysisTestSubjectFilter.addEventListener('change', renderAnalysis);
    if (analysisTestTypeFilter) analysisTestTypeFilter.addEventListener('change', renderAnalysis);
    if (analysisTestTopicFilter) analysisTestTopicFilter.addEventListener('change', renderAnalysis);

    // Drilldown Sessions Modal
    if (btnCloseDrilldownModal) btnCloseDrilldownModal.addEventListener('click', () => drilldownSessionsModal.classList.add('hidden'));
    if (btnDismissDrilldownModal) btnDismissDrilldownModal.addEventListener('click', () => drilldownSessionsModal.classList.add('hidden'));

    // Add subject
    document.getElementById('btnAddSubject').addEventListener('click', addSubject);
  }

  // --- Stopwatch Logic ---
  function syncAnalysisIfActive() {
    const analysisTabPane = document.getElementById('tab-analysis');
    if (analysisTabPane && analysisTabPane.classList.contains('active')) {
      renderAnalysis();
    }
  }

  function startStopwatch() {
    if (!swStarted) {
      const effSub = getEffectiveSwSubject();
      if (!effSub) {
        alert(isMultiSubjectTestModeJS()
          ? 'Please select at least one subject before starting the test.'
          : 'Please select a subject.');
        return;
      }
      swStarted = true;
      swStartTime = new Date();
      swElapsedSec = 0;
      swPauses = 0;
      setInputsDisabled(true);
    }
    swRunning = true;
    swInterval = setInterval(() => {
      swElapsedSec++;
      swClock.textContent = formatDuration(swElapsedSec);
      updateGoalWidget();
      syncAnalysisIfActive();
    }, 1000);

    btnSwStart.disabled = true;
    btnSwPause.disabled = false;
    btnSwPause.textContent = 'Pause';
    btnSwStop.disabled = false;
    btnSwReset.disabled = false;
    persistActiveSession();
  }

  function togglePauseStopwatch() {
    if (!swStarted) return;
    if (swRunning) {
      clearInterval(swInterval);
      swRunning = false;
      swPauses++;
      btnSwPause.textContent = 'Resume';
      btnSwStart.disabled = false;
    } else {
      swRunning = true;
      swInterval = setInterval(() => {
        swElapsedSec++;
        swClock.textContent = formatDuration(swElapsedSec);
        updateGoalWidget();
        syncAnalysisIfActive();
      }, 1000);
      btnSwPause.textContent = 'Pause';
      btnSwStart.disabled = true;
    }
    persistActiveSession();
  }

  function stopStopwatch() {
    if (!swStarted) return;
    if (swRunning) {
      clearInterval(swInterval);
      swRunning = false;
    }

    const actType = swActivityType.value;
    if (actType === 'Questions') {
      const qType = swQuestionType.value;
      if (qType === 'Practice Book Questions' || qType === 'Previous Year Questions') {
        questionsPromptModal.classList.remove('hidden');
        pendingLogAction = (qSolved) => finalizeStopwatchLog(qSolved);
        return;
      }
    } else if (actType === 'Test' && testPromptModal) {
      if (testAskedCountInput) testAskedCountInput.value = '';
      if (testAttemptedCountInput) testAttemptedCountInput.value = '';
      if (testCorrectCountInput) testCorrectCountInput.value = '';
      if (testTotalMarksInput) testTotalMarksInput.value = '';
      if (testObtainedMarksInput) testObtainedMarksInput.value = '';
      if (testNegativeMarksInput) testNegativeMarksInput.value = '';
      testPromptModal.classList.remove('hidden');
      pendingLogAction = (metrics) => finalizeStopwatchLog(metrics && metrics.asked ? metrics.asked : 0, metrics);
      return;
    }
    finalizeStopwatchLog(0, null);
  }

  function parseTestMetrics(desc) {
    let asked = 0, attempted = 0, correct = 0;
    let totalMarks = 0, obtainedMarks = 0, negativeMarks = 0, hasMarks = false;
    if (!desc) return { asked, attempted, correct, totalMarks, obtainedMarks, negativeMarks, hasMarks };
    const askedMatch = desc.match(/Asked:\s*(\d+)/);
    const attMatch = desc.match(/Attempted:\s*(\d+)/);
    const correctMatch = desc.match(/Correct:\s*(\d+)/);
    const marksMatch = desc.match(/Marks:\s*(-?\d+(?:\.\d+)?)\/(\d+(?:\.\d+)?)/);
    const negMatch = desc.match(/Neg:\s*(\d+(?:\.\d+)?)/);
    if (askedMatch) asked = parseInt(askedMatch[1], 10) || 0;
    if (attMatch) attempted = parseInt(attMatch[1], 10) || 0;
    if (correctMatch) correct = parseInt(correctMatch[1], 10) || 0;
    if (marksMatch) {
      obtainedMarks = parseFloat(marksMatch[1]) || 0;
      totalMarks = parseFloat(marksMatch[2]) || 0;
      hasMarks = true;
    }
    if (negMatch) {
      negativeMarks = parseFloat(negMatch[1]) || 0;
      hasMarks = true;
    }
    return { asked, attempted, correct, totalMarks, obtainedMarks, negativeMarks, hasMarks };
  }

  function formatMarkValueJS(val) {
    if (Math.abs(val - Math.round(val)) < 1e-6) return String(Math.round(val));
    return val.toFixed(2).replace(/0+$/, '').replace(/\.$/, '');
  }

  function parseTestTypeAndName(desc) {
    if (!desc || !desc.startsWith('Test: ')) return { testType: 'Test', testName: '-' };
    let content = desc.substring('Test: '.length);
    const metaIdx = content.indexOf(' (Asked:');
    if (metaIdx !== -1) content = content.substring(0, metaIdx);
    const commaIdx = content.indexOf(',');
    if (commaIdx !== -1) {
      const tType = content.substring(0, commaIdx).trim();
      const tName = content.substring(commaIdx + 1).trim();
      return { testType: tType || 'Test', testName: tName || '-' };
    }
    return { testType: content.trim() || 'Test', testName: '-' };
  }

  function finalizeStopwatchLog(questionsSolved, testMetricsInput = null) {
    const actType = swActivityType.value;
    let actDetail = '';
    if (actType === 'General') actDetail = swActivityDetail.value.trim();
    else if (actType === 'Lecture') actDetail = `Lecture: Ch ${swLectureChapter.value.trim()}, Lec ${swLectureNum.value.trim()}`;
    else if (actType === 'Revision') {
      const rTopic = swRevisionTopic.value === '__ADD_NEW__' ? '' : swRevisionTopic.value;
      actDetail = `Revision: ${rTopic}`;
    } else if (actType === 'Test') {
      const tType = swTestType ? swTestType.value : 'Topic-wise Test';
      const tName = getEffectiveSwTestTopics();
      actDetail = `Test: ${tType}${tName ? ', ' + tName : ''}`;
    }
    else if (actType === 'Questions') {
      const qType = swQuestionType.value;
      const qDesc = swQuestionTopic.value === '__ADD_NEW__' ? '' : swQuestionTopic.value;
      if (questionsSolved > 0) {
        const avg = formatAvgQTime(swElapsedSec / questionsSolved);
        actDetail = `Questions: ${qType}${qDesc ? ', ' + qDesc : ''} (Solved: ${questionsSolved}, Avg Time: ${avg})`;
      } else {
        actDetail = `Questions: ${qType}${qDesc ? ', ' + qDesc : ''}`;
      }
    }

    const isResumedSw = resumedSession && resumedSession.type === 'STOPWATCH';
    const totalPauses = isResumedSw ? ((resumedSession.pauseCount || 0) + swPauses) : swPauses;
    const totalQuestions = isResumedSw ? ((resumedSession.questionsSolved || 0) + questionsSolved) : questionsSolved;
    const durationSec = Math.max(1, swElapsedSec);

    if (actType === 'Questions' && totalQuestions > 0) {
      const qType = swQuestionType.value;
      const qDesc = swQuestionTopic.value === '__ADD_NEW__' ? '' : swQuestionTopic.value;
      const avg = formatAvgQTime(durationSec / totalQuestions);
      actDetail = `Questions: ${qType}${qDesc ? ', ' + qDesc : ''} (Solved: ${totalQuestions}, Avg Time: ${avg})`;
    } else if (actType === 'Test') {
      const tmIn = testMetricsInput || { asked: questionsSolved, attempted: 0, correct: 0, totalMarks: 0, obtainedMarks: 0, negativeMarks: 0, hasMarks: false };
      const prevMetrics = isResumedSw ? parseTestMetrics(resumedSession.description) : { asked: 0, attempted: 0, correct: 0, totalMarks: 0, obtainedMarks: 0, negativeMarks: 0, hasMarks: false };
      const totalAsked = prevMetrics.asked + (tmIn.asked || 0);
      const totalAttempted = prevMetrics.attempted + (tmIn.attempted || 0);
      const totalCorrect = prevMetrics.correct + (tmIn.correct || 0);
      let totalMarks = tmIn.totalMarks || 0;
      let obtainedMarks = tmIn.obtainedMarks || 0;
      let negativeMarks = tmIn.negativeMarks || 0;
      let hasMarks = Boolean(tmIn.hasMarks);
      if (prevMetrics.hasMarks) {
        totalMarks += prevMetrics.totalMarks;
        obtainedMarks += prevMetrics.obtainedMarks;
        negativeMarks += prevMetrics.negativeMarks;
        hasMarks = true;
      }
      const tType = swTestType ? swTestType.value : 'Topic-wise Test';
      const tName = getEffectiveSwTestTopics();
      const base = `Test: ${tType}${tName ? ', ' + tName : ''}`;
      if (totalAsked > 0 || totalAttempted > 0 || hasMarks) {
        const accDenom = totalAttempted > 0 ? totalAttempted : totalAsked;
        const parts = [`Asked: ${totalAsked}`];
        if (totalAttempted > 0) parts.push(`Attempted: ${totalAttempted}`);
        parts.push(`Correct: ${totalCorrect}`);
        if (hasMarks) {
          parts.push(`Marks: ${formatMarkValueJS(obtainedMarks)}/${formatMarkValueJS(totalMarks)}`);
          parts.push(`Neg: ${formatMarkValueJS(negativeMarks)}`);
        }
        if (accDenom > 0) {
          const acc = ((totalCorrect * 100.0) / accDenom).toFixed(1);
          const avg = formatAvgQTime(durationSec / accDenom);
          parts.push(`Acc: ${acc}%`);
          parts.push(`Avg: ${avg}`);
        }
        actDetail = `${base} (${parts.join(', ')})`;
      } else {
        actDetail = base;
      }
    }

    const payload = {
      type: 'STOPWATCH',
      subject: getEffectiveSwSubject() || swSubject.value,
      startTime: (swStartTime || new Date()).toISOString(),
      endTime: new Date().toISOString(),
      durationSeconds: String(durationSec),
      description: actDetail,
      pauseCount: String(totalPauses),
      questionsSolved: String(totalQuestions)
    };
    if (isResumedSw && typeof resumedSession.index === 'number') {
      payload.index = String(resumedSession.index);
    }

    fetch('/api/sessions', {
      method: (isResumedSw && typeof resumedSession.index === 'number') ? 'PUT' : 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify(payload)
    }).then(async () => {
      resumedSession = null;
      await fetch('/api/active-session', {method: 'DELETE'});
      resetStopwatch();
      const res = await fetch('/api/sessions');
      sessions = await res.json();
      renderLogs();
      updateGoalWidget();
      alert("Stopwatch session logged.");
    });
  }

  function resetStopwatch() {
    clearInterval(swInterval);
    swRunning = false;
    swStarted = false;
    swElapsedSec = 0;
    swPauses = 0;
    swStartTime = null;
    resumedSession = null;
    swClock.textContent = '00:00:00';
    btnSwStart.disabled = false;
    btnSwPause.disabled = true;
    btnSwPause.textContent = 'Pause';
    btnSwStop.disabled = true;
    btnSwReset.disabled = true;
    setInputsDisabled(false);
    fetch('/api/active-session', {method: 'DELETE'});
  }

  function setInputsDisabled(disabled) {
    swSubject.disabled = disabled;
    swActivityType.disabled = disabled;
    swActivityDetail.disabled = disabled;
    swQuestionType.disabled = disabled;
    swQuestionTopic.disabled = disabled;
    swLectureChapter.disabled = disabled;
    swLectureNum.disabled = disabled;
    swRevisionTopic.disabled = disabled;
    if (swTestType) swTestType.disabled = disabled;
    if (swTestName) swTestName.disabled = disabled;
    if (btnSwMultiSubject) btnSwMultiSubject.disabled = disabled;
    if (disabled && swMultiSubjectDropdown) swMultiSubjectDropdown.classList.add('hidden');
  }

  // --- Timer Logic ---
  function startTimer() {
    if (!timerStarted) {
      const h = parseInt(timerHours.value) || 0;
      const m = parseInt(timerMinutes.value) || 0;
      const s = parseInt(timerSeconds.value) || 0;
      timerTotalSec = h * 3600 + m * 60 + s;
      timerRemainingSec = timerTotalSec;

      if (timerTotalSec <= 0) {
        alert("Please set a time greater than 0.");
        return;
      }

      timerStarted = true;
      timerStartTime = new Date();
      timerPauses = 0;
      timerSubject.disabled = true;
      timerInputsGroup.classList.add('hidden');
    }

    timerRunning = true;
    timerInterval = setInterval(() => {
      timerRemainingSec--;
      timerClock.textContent = formatDuration(Math.max(0, timerRemainingSec));
      updateGoalWidget();
      syncAnalysisIfActive();

      if (timerRemainingSec <= 0) {
        clearInterval(timerInterval);
        timerRunning = false;
        alert("Timer finished! Logging session.");
        finalizeTimerLog(timerTotalSec);
      }
    }, 1000);

    btnTimerStart.disabled = true;
    btnTimerPause.disabled = false;
    btnTimerPause.textContent = 'Pause';
    btnTimerStop.disabled = false;
    btnTimerReset.disabled = false;
    persistActiveSession();
  }

  function togglePauseTimer() {
    if (!timerStarted) return;
    if (timerRunning) {
      clearInterval(timerInterval);
      timerRunning = false;
      timerPauses++;
      btnTimerPause.textContent = 'Resume';
      btnTimerStart.disabled = false;
    } else {
      timerRunning = true;
      timerInterval = setInterval(() => {
        timerRemainingSec--;
        timerClock.textContent = formatDuration(Math.max(0, timerRemainingSec));
        updateGoalWidget();
        syncAnalysisIfActive();
        if (timerRemainingSec <= 0) {
          clearInterval(timerInterval);
          timerRunning = false;
          alert("Timer finished! Logging session.");
          finalizeTimerLog(timerTotalSec);
        }
      }, 1000);
      btnTimerPause.textContent = 'Pause';
      btnTimerStart.disabled = true;
    }
    persistActiveSession();
  }

  function stopTimer() {
    if (!timerStarted) return;
    if (timerRunning) {
      clearInterval(timerInterval);
      timerRunning = false;
    }
    const elapsed = timerTotalSec - timerRemainingSec;
    if (elapsed > 0) {
      finalizeTimerLog(elapsed);
    } else {
      resetTimer();
    }
  }

  function finalizeTimerLog(elapsedSec) {
    const isResumedTimer = resumedSession && resumedSession.type === 'TIMER';
    const totalDuration = isResumedTimer ? ((resumedSession.durationSeconds || 0) + elapsedSec) : elapsedSec;
    const totalPauses = isResumedTimer ? ((resumedSession.pauseCount || 0) + timerPauses) : timerPauses;

    const payload = {
      type: 'TIMER',
      subject: timerSubject.value || 'General',
      startTime: (timerStartTime || new Date()).toISOString(),
      endTime: new Date().toISOString(),
      durationSeconds: String(totalDuration),
      description: isResumedTimer && resumedSession.description ? resumedSession.description : 'Timer Session',
      pauseCount: String(totalPauses),
      questionsSolved: '0'
    };
    if (isResumedTimer && typeof resumedSession.index === 'number') {
      payload.index = String(resumedSession.index);
    }

    fetch('/api/sessions', {
      method: (isResumedTimer && typeof resumedSession.index === 'number') ? 'PUT' : 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify(payload)
    }).then(async () => {
      resumedSession = null;
      await fetch('/api/active-session', {method: 'DELETE'});
      resetTimer();
      const res = await fetch('/api/sessions');
      sessions = await res.json();
      renderLogs();
      updateGoalWidget();
      alert("Timer session logged.");
    });
  }

  function resetTimer() {
    clearInterval(timerInterval);
    timerRunning = false;
    timerStarted = false;
    timerTotalSec = 0;
    timerRemainingSec = 0;
    timerPauses = 0;
    resumedSession = null;
    timerClock.textContent = '00:00:00';
    btnTimerStart.disabled = false;
    btnTimerPause.disabled = true;
    btnTimerPause.textContent = 'Pause';
    btnTimerStop.disabled = true;
    btnTimerReset.disabled = true;
    timerSubject.disabled = false;
    timerInputsGroup.classList.remove('hidden');
    fetch('/api/active-session', {method: 'DELETE'});
  }

  // --- Heartbeat & Persistence ---
  function initHeartbeat() {
    setInterval(() => {
      if (swStarted || timerStarted) {
        persistActiveSession();
      }
    }, 5000);
  }

  function persistActiveSession() {
    if (!swStarted && !timerStarted) return Promise.resolve();
    let payload = {};
    if (swStarted) {
      payload = {
        mode: 'STOPWATCH',
        subject: swSubject.value,
        sessionStart: (swStartTime || new Date()).toISOString(),
        elapsedSeconds: String(swElapsedSec),
        pauseCount: String(swPauses),
        isRunning: String(swRunning),
        activityType: swActivityType.value,
        activityDetail: swActivityDetail.value || '',
        timerTotalSeconds: '0',
        timerRemainingSeconds: '0'
      };
    } else {
      payload = {
        mode: 'TIMER',
        subject: timerSubject.value,
        sessionStart: (timerStartTime || new Date()).toISOString(),
        elapsedSeconds: String(timerTotalSec - timerRemainingSec),
        pauseCount: String(timerPauses),
        isRunning: String(timerRunning),
        activityType: 'General',
        activityDetail: '',
        timerTotalSeconds: String(timerTotalSec),
        timerRemainingSeconds: String(timerRemainingSec)
      };
    }

    return fetch('/api/active-session', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify(payload)
    }).catch(e => console.error(e));
  }

  // --- Session Recovery Prompt ---
  function promptRecovery(state) {
    const isSw = state.mode === 'STOPWATCH';
    const durStr = formatDuration(state.elapsedSeconds);
    recoveryDetails.innerHTML = `
      <table style="width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 14px;">
        <tr><td style="padding: 4px; color: var(--text-muted);">Mode:</td><td style="font-weight: 700;">${isSw ? 'Stopwatch' : 'Timer'}</td></tr>
        <tr><td style="padding: 4px; color: var(--text-muted);">Subject:</td><td style="font-weight: 700;">${state.subject}</td></tr>
        <tr><td style="padding: 4px; color: var(--text-muted);">Duration:</td><td style="font-weight: 700;">${durStr}</td></tr>
        <tr><td style="padding: 4px; color: var(--text-muted);">Activity:</td><td style="font-weight: 700;">${state.activityDetail || state.activityType}</td></tr>
        <tr><td style="padding: 4px; color: var(--text-muted);">Started At:</td><td style="font-weight: 700;">${state.sessionStart}</td></tr>
      </table>
    `;
    recoveryModal.classList.remove('hidden');

    btnResumeRecovered.onclick = () => {
      recoveryModal.classList.add('hidden');
      const startDt = new Date(state.sessionStart);
      const lastHbDt = state.lastHeartbeat ? new Date(state.lastHeartbeat) : null;
      const nowDt = new Date();
      const offlineGapMs = (lastHbDt && nowDt > lastHbDt) ? (nowDt.getTime() - lastHbDt.getTime()) : 0;
      const adjustedStart = new Date(startDt.getTime() + offlineGapMs);

      if (isSw) {
        document.querySelector('[data-tab="stopwatch"]').click();
        swSubject.value = state.subject;
        swSubjectDisplay.textContent = 'Subject: ' + state.subject;
        applyStopwatchDescription(state.subject, state.activityDetail || '');
        swStartTime = adjustedStart;
        swElapsedSec = state.elapsedSeconds;
        swPauses = state.pauseCount;
        swStarted = true;
        swRunning = false;
        swClock.textContent = durStr;
        btnSwStart.disabled = false;
        btnSwPause.disabled = false;
        btnSwPause.textContent = 'Resume';
        btnSwStop.disabled = false;
        btnSwReset.disabled = false;
        setInputsDisabled(true);
      } else {
        document.querySelector('[data-tab="timer"]').click();
        timerSubject.value = state.subject;
        timerSubjectDisplay.textContent = 'Subject: ' + state.subject;
        timerStartTime = adjustedStart;
        timerTotalSec = state.timerTotalSeconds;
        timerRemainingSec = state.timerRemainingSeconds;
        timerPauses = state.pauseCount;
        timerStarted = true;
        timerRunning = false;
        timerClock.textContent = formatDuration(timerRemainingSec);
        btnTimerStart.disabled = false;
        btnTimerPause.disabled = false;
        btnTimerPause.textContent = 'Resume';
        btnTimerStop.disabled = false;
        btnTimerReset.disabled = false;
        timerInputsGroup.classList.add('hidden');
      }
      persistActiveSession();
    };

    btnSaveRecovered.onclick = () => {
      recoveryModal.classList.add('hidden');
      const payload = {
        type: state.mode,
        subject: state.subject,
        startTime: state.sessionStart,
        endTime: state.lastHeartbeat || new Date().toISOString(),
        durationSeconds: String(state.elapsedSeconds),
        description: state.activityDetail || 'Recovered Session',
        pauseCount: String(state.pauseCount),
        questionsSolved: '0'
      };
      fetch('/api/sessions', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify(payload)
      }).then(async () => {
        await fetch('/api/active-session', {method: 'DELETE'});
        const res = await fetch('/api/sessions');
        sessions = await res.json();
        renderLogs();
        updateGoalWidget();
        alert("Interrupted session saved to logs.");
      });
    };

    btnDiscardRecovered.onclick = () => {
      recoveryModal.classList.add('hidden');
      fetch('/api/active-session', {method: 'DELETE'});
    };
  }

  // --- Questions Prompt Actions ---
  btnConfirmQuestions.addEventListener('click', () => {
    const qCount = parseInt(questionsSolvedCountInput.value) || 0;
    questionsPromptModal.classList.add('hidden');
    if (pendingLogAction) pendingLogAction(qCount);
  });
  btnSkipQuestions.addEventListener('click', () => {
    questionsPromptModal.classList.add('hidden');
    if (pendingLogAction) pendingLogAction(0);
  });

  if (btnConfirmTest) {
    btnConfirmTest.addEventListener('click', () => {
      const asked = parseInt(testAskedCountInput ? testAskedCountInput.value : '0', 10) || 0;
      const attempted = parseInt(testAttemptedCountInput ? testAttemptedCountInput.value : '0', 10) || 0;
      const correct = parseInt(testCorrectCountInput ? testCorrectCountInput.value : '0', 10) || 0;
      const tmRaw = testTotalMarksInput ? testTotalMarksInput.value.trim() : '';
      const omRaw = testObtainedMarksInput ? testObtainedMarksInput.value.trim() : '';
      const nmRaw = testNegativeMarksInput ? testNegativeMarksInput.value.trim() : '';
      const totalMarks = tmRaw ? parseFloat(tmRaw) : 0;
      const obtainedMarks = omRaw ? parseFloat(omRaw) : 0;
      const negativeMarks = nmRaw ? parseFloat(nmRaw) : 0;
      const hasMarks = Boolean(tmRaw || omRaw || nmRaw);

      if (asked < 0 || attempted < 0 || correct < 0 || totalMarks < 0 || negativeMarks < 0) {
        alert("Counts, Total Marks, and Negative Marks cannot be negative.");
        return;
      }
      if (asked > 0 && attempted > asked) {
        alert("Attempted questions cannot exceed questions asked.");
        return;
      }
      if (attempted > 0 && correct > attempted) {
        alert("Questions correct cannot exceed attempted questions.");
        return;
      }
      if (asked > 0 && correct > asked) {
        alert("Questions correct cannot exceed questions asked.");
        return;
      }
      if (totalMarks > 0 && obtainedMarks > totalMarks) {
        alert("Obtained marks cannot exceed total marks.");
        return;
      }
      testPromptModal.classList.add('hidden');
      if (pendingLogAction) pendingLogAction({ asked, attempted, correct, totalMarks, obtainedMarks, negativeMarks, hasMarks });
    });
  }
  if (btnSkipTest) {
    btnSkipTest.addEventListener('click', () => {
      testPromptModal.classList.add('hidden');
      if (pendingLogAction) pendingLogAction(null);
    });
  }

  // Selected session in logs
  let selectedSessionIndex = null;

  // --- Logs Table Rendering ---
  function renderLogs() {
    const search = logsSearch.value.toLowerCase().trim();
    const sub = logsSubjectFilter.value;
    const mode = logsModeFilter.value;
    const date = logsDateFilter.value;

    const filtered = sessions.filter(s => {
      if (sub !== 'All' && s.subject !== sub) return false;
      if (mode !== 'All' && s.type !== mode) return false;
      if (search) {
        const text = `${s.subject} ${s.description} ${s.type}`.toLowerCase();
        if (!text.includes(search)) return false;
      }
      if (date !== 'All') {
        const todaySd = getCurrentStudyDateStr();
        const allocs = allocateSessionJS(s, studyDayPrefs.effectiveBoundaryMinutes || 0);
        if (date === 'Today' && !allocs.some(a => a.studyDate === todaySd)) return false;
        if (date === 'Yesterday') {
          const yestSd = addDaysToYmd(todaySd, -1);
          if (!allocs.some(a => a.studyDate === yestSd)) return false;
        }
        if (date === 'Week') {
          const weekRange = resolveStudyDayRangeJS('This Week');
          if (!allocs.some(a => a.studyDate >= weekRange.start && a.studyDate <= weekRange.end)) return false;
        }
        if (date === 'Month') {
          const monthRange = resolveStudyDayRangeJS('This Month');
          if (!allocs.some(a => a.studyDate >= monthRange.start && a.studyDate <= monthRange.end)) return false;
        }
      }
      return true;
    });

    logsTableBody.innerHTML = '';
    filtered.slice().reverse().forEach((s) => {
      const tr = document.createElement('tr');
      if (selectedSessionIndex === s.index) {
        tr.classList.add('selected-row');
      }
      const startFmt = s.startTime.replace('T', ' ').substring(0, 19);
      const endFmt = s.endTime.replace('T', ' ').substring(0, 19);
      const durFmt = formatDuration(s.durationSeconds);
      const calDateOnly = s.startTime.substring(0, 10);
      const startDt = parseLocalDateTime(s.startTime);
      const studyDateOnly = startDt ? getStudyDateStr(startDt, studyDayPrefs.effectiveBoundaryMinutes || 0) : calDateOnly;
      const dateDisplay = studyDateOnly !== calDateOnly
        ? `${calDateOnly} <span class="badge-web" title="Assigned to logical study day ${studyDateOnly}">Study: ${studyDateOnly}</span>`
        : calDateOnly;

      tr.innerHTML = `
        <td>${dateDisplay}</td>
        <td><span class="badge-web">${s.type}</span></td>
        <td><b>${s.subject}</b></td>
        <td>${s.description || '-'}</td>
        <td>${startFmt.substring(11)}</td>
        <td>${endFmt.substring(11)}</td>
        <td><b>${durFmt}</b></td>
        <td><button class="btn-delete-item" data-idx="${s.index}">✕</button></td>
      `;

      tr.addEventListener('click', (e) => {
        if (e.target.classList.contains('btn-delete-item')) return;
        selectedSessionIndex = s.index;
        logsTableBody.querySelectorAll('tr').forEach(r => r.classList.remove('selected-row'));
        tr.classList.add('selected-row');
      });

      tr.addEventListener('dblclick', (e) => {
        if (e.target.classList.contains('btn-delete-item')) return;
        selectedSessionIndex = s.index;
        openEditSessionModal(s);
      });

      logsTableBody.appendChild(tr);
    });

    logsTableFooter.textContent = `Showing ${filtered.length} of ${sessions.length} sessions`;

    document.querySelectorAll('.btn-delete-item').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        const idx = btn.dataset.idx;
        if (confirm("Delete this session record?")) {
          fetch(`/api/sessions?index=${idx}`, {method: 'DELETE'}).then(async () => {
            const res = await fetch('/api/sessions');
            sessions = await res.json();
            renderLogs();
            updateGoalWidget();
          });
        }
      });
    });
  }

  // --- Goal Widget ---
  function updateGoalWidget() {
    const todayAllocs = allocateSessionsForPeriodJS(getSessionsForAnalysis(), 'Today');
    const todaySec = todayAllocs.reduce((acc, a) => acc + a.allocatedActiveSeconds, 0);

    const todayMin = Math.floor(todaySec / 60);
    const pct = dailyGoalMinutes > 0 ? Math.min(100, Math.round((todayMin / dailyGoalMinutes) * 100)) : 0;

    goalText.textContent = `Today: ${todayMin} / ${dailyGoalMinutes} min (${pct}%)`;
    goalProgressFill.style.width = pct + '%';
  }

  // --- Analysis Tab Rendering ---
  function getSessionsForAnalysis() {
    const list = [...sessions];

    // Synthesize live Stopwatch session if started
    if (swStarted && swSubject && swSubject.value) {
      const actType = swActivityType ? swActivityType.value : "General";
      let actDetail = '';
      if (actType === 'General') actDetail = swActivityDetail ? swActivityDetail.value.trim() : '';
      else if (actType === 'Lecture') actDetail = `Lecture: Ch ${swLectureChapter ? swLectureChapter.value.trim() : ''}, Lec ${swLectureNum ? swLectureNum.value.trim() : ''}`;
      else if (actType === 'Revision') {
        const rTopic = (swRevisionTopic && swRevisionTopic.value !== '__ADD_NEW__') ? swRevisionTopic.value : '';
        actDetail = `Revision: ${rTopic}`;
      } else if (actType === 'Questions') {
        const qType = swQuestionType ? swQuestionType.value : 'Questions';
        const qDesc = (swQuestionTopic && swQuestionTopic.value !== '__ADD_NEW__') ? swQuestionTopic.value : '';
        actDetail = `Questions: ${qType}${qDesc ? ', ' + qDesc : ''}`;
      } else if (actType === 'Test') {
        const tType = swTestType ? swTestType.value : 'Topic-wise Test';
        const tName = getEffectiveSwTestTopics();
        actDetail = `Test: ${tType}${tName ? ', ' + tName : ''}`;
      }

      list.push({
        type: 'STOPWATCH',
        subject: getEffectiveSwSubject() || swSubject.value,
        startTime: (swStartTime || new Date()).toISOString(),
        endTime: new Date().toISOString(),
        durationSeconds: Math.max(1, swElapsedSec),
        description: actDetail,
        pauseCount: swPauses || 0,
        questionsSolved: 0
      });
    }

    // Synthesize live Timer session if started
    if (timerStarted && timerSubject && timerSubject.value) {
      const elapsed = Math.max(1, timerTotalSec - timerRemainingSec);
      list.push({
        type: 'TIMER',
        subject: timerSubject.value,
        startTime: (timerStartTime || new Date()).toISOString(),
        endTime: new Date().toISOString(),
        durationSeconds: elapsed,
        description: 'Timer Session',
        pauseCount: timerPauses || 0,
        questionsSolved: 0
      });
    }

    return list;
  }

  function getFilteredSessionsForPeriod(period) {
    const allocs = allocateSessionsForPeriodJS(getSessionsForAnalysis(), period);
    const seen = new Set();
    const out = [];
    allocs.forEach(a => {
      if (!seen.has(a.originalSession)) {
        seen.add(a.originalSession);
        out.push(a.originalSession);
      }
    });
    return out;
  }

  function calculateGoalStreakStats(targetDateOrYmd) {
    const dailyGoalMin = dailyGoalMinutes;
    const secondsPerDay = {};
    const all = getSessionsForAnalysis();
    const bMin = studyDayPrefs.effectiveBoundaryMinutes || 0;

    all.forEach(s => {
      allocateSessionJS(s, bMin).forEach(alloc => {
        secondsPerDay[alloc.studyDate] = (secondsPerDay[alloc.studyDate] || 0) + alloc.allocatedActiveSeconds;
      });
    });

    const targetDateStr = (typeof targetDateOrYmd === 'string')
      ? targetDateOrYmd
      : formatLocalDateYmd(targetDateOrYmd);
    const todayMin = Math.floor((secondsPerDay[targetDateStr] || 0) / 60);
    const todayGoalMet = todayMin >= dailyGoalMin;

    const metGoal = (ymd) => Math.floor((secondsPerDay[ymd] || 0) / 60) >= dailyGoalMin;

    let currentStreak = 0;
    if (metGoal(targetDateStr)) {
      let dStr = targetDateStr;
      while (metGoal(dStr)) {
        currentStreak++;
        dStr = addDaysToYmd(dStr, -1);
      }
    } else {
      let dStr = addDaysToYmd(targetDateStr, -1);
      while (metGoal(dStr)) {
        currentStreak++;
        dStr = addDaysToYmd(dStr, -1);
      }
    }

    let maxStreak = 0;
    const allDates = Object.keys(secondsPerDay).sort();
    if (allDates.length > 0) {
      let dStr = allDates[0];
      let running = 0;
      while (dStr <= targetDateStr) {
        if (metGoal(dStr)) {
          running++;
          if (running > maxStreak) maxStreak = running;
        } else {
          running = 0;
        }
        dStr = addDaysToYmd(dStr, 1);
      }
    }

    return {
      todayMinutes: todayMin,
      dailyGoalMinutes: dailyGoalMin,
      todayGoalMet,
      currentStreak,
      maxStreak
    };
  }

  function renderAnalysis() {
    const period = analysisPeriodSelect ? analysisPeriodSelect.value : "Today";
    const allSessions = getSessionsForAnalysis();
    const filteredAllocations = allocateSessionsForPeriodJS(allSessions, period);
    const filteredSessions = [];
    const seenOrig = new Set();
    filteredAllocations.forEach(a => {
      if (!seenOrig.has(a.originalSession)) {
        seenOrig.add(a.originalSession);
        filteredSessions.push(a.originalSession);
      }
    });

    const todayStr = getCurrentStudyDateStr();
    const today = parseYmdToLocalDate(todayStr);
    const isSingleDay = (period === "Today" || period === "Yesterday");
    const singleDayTargetStr = (period === "Yesterday") ? addDaysToYmd(todayStr, -1) : todayStr;

    // 1. Goal & Streak Card
    const goalStats = calculateGoalStreakStats(singleDayTargetStr);
    const goalProgEl = document.getElementById('analysisGoalProgress');
    const goalFillEl = document.getElementById('analysisGoalFill');
    const streakEl = document.getElementById('analysisStreakLabel');

    if (isSingleDay) {
      const prefix = period === "Yesterday" ? "Yesterday" : "Today";
      const pct = goalStats.dailyGoalMinutes > 0 ? Math.round((goalStats.todayMinutes * 100) / goalStats.dailyGoalMinutes) : 0;
      if (goalProgEl) goalProgEl.textContent = `${prefix}: ${goalStats.todayMinutes} / ${goalStats.dailyGoalMinutes} mins (${pct}%)`;
      if (goalFillEl) {
        goalFillEl.style.width = Math.min(100, pct) + '%';
        goalFillEl.style.backgroundColor = goalStats.todayGoalMet ? 'var(--success-color, #2e8b57)' : 'var(--accent-color)';
      }
    } else {
      let daysInPeriod = 1;
      if (period === "This Week") {
        const day = today.getDay();
        daysInPeriod = (day === 0 ? 7 : day);
      } else if (period === "Last 7 Days") {
        daysInPeriod = 7;
      } else if (period === "This Month") {
        daysInPeriod = today.getDate();
      } else if (period === "Last 30 Days") {
        daysInPeriod = 30;
      } else if (period === "All Time") {
        if (filteredAllocations.length > 0) {
          let earliestStr = filteredAllocations.map(a => a.studyDate).sort()[0];
          const earliest = parseYmdToLocalDate(earliestStr);
          daysInPeriod = Math.max(1, Math.round((today - earliest) / (1000 * 60 * 60 * 24)) + 1);
        }
      }
      const totalFilteredSec = filteredAllocations.reduce((acc, a) => acc + a.allocatedActiveSeconds, 0);
      const avgMinutes = totalFilteredSec / (daysInPeriod * 60.0);
      const pct = goalStats.dailyGoalMinutes > 0 ? Math.round((avgMinutes * 100.0) / goalStats.dailyGoalMinutes) : 0;
      if (goalProgEl) goalProgEl.textContent = `Average: ${avgMinutes.toFixed(1)} / ${goalStats.dailyGoalMinutes} mins (${pct}%)`;
      if (goalFillEl) {
        goalFillEl.style.width = Math.min(100, pct) + '%';
        goalFillEl.style.backgroundColor = (avgMinutes >= goalStats.dailyGoalMinutes) ? 'var(--success-color, #2e8b57)' : 'var(--accent-color)';
      }
    }

    if (streakEl) {
      streakEl.textContent = `Streak: ${goalStats.currentStreak} days ${goalStats.currentStreak > 0 ? "🔥" : "💤"} (Max: ${goalStats.maxStreak} 🏆)`;
    }

    // 2. Total Sessions Card (filtered by analysisSessionTypeFilter)
    const typeFilter = analysisSessionTypeFilter ? analysisSessionTypeFilter.value : "All";
    const cardAllocs = filteredAllocations.filter(alloc => {
      const desc = alloc.originalSession.description || "";
      if (typeFilter === "All") return true;
      if (typeFilter === "Questions") return desc.startsWith("Questions: ");
      if (typeFilter === "Revision") return desc.startsWith("Revision: ");
      if (typeFilter === "Lecture") return desc.startsWith("Lecture: ");
      if (typeFilter === "Test") return desc.startsWith("Test: ");
      if (typeFilter === "General") {
        return !desc.startsWith("Questions: ") && !desc.startsWith("Revision: ") && !desc.startsWith("Lecture: ") && !desc.startsWith("Test: ");
      }
      return true;
    });

    let cardSessionsCount = cardAllocs.filter(a => a.attributesDiscreteMetrics).length;
    if (cardSessionsCount === 0 && cardAllocs.length > 0) {
      cardSessionsCount = new Set(cardAllocs.map(a => a.originalSession)).size;
    }
    const cardSeconds = cardAllocs.reduce((acc, a) => acc + a.allocatedActiveSeconds, 0);
    let cardSpanSeconds = 0;
    cardAllocs.forEach(a => {
      if (a.intervalStart && a.intervalEnd) {
        cardSpanSeconds += Math.max(0, (a.intervalEnd.getTime() - a.intervalStart.getTime()) / 1000);
      } else {
        cardSpanSeconds += a.allocatedActiveSeconds;
      }
    });
    const cardEfficiency = cardSpanSeconds > 0 ? ((cardSeconds / cardSpanSeconds) * 100.0) : 100.0;

    document.getElementById('analysisTotalSessions').textContent = cardSessionsCount;
    document.getElementById('analysisAvgSessionDuration').textContent = "Avg Duration: " + (cardSessionsCount > 0 ? formatDuration(Math.round(cardSeconds / cardSessionsCount)) : "00:00:00");
    document.getElementById('analysisStudyEfficiency').textContent = `Study Efficiency: ${cardEfficiency.toFixed(1)}%`;

    // 3. Total Duration Card (Overall filtered)
    const overallSeconds = filteredAllocations.reduce((acc, a) => acc + a.allocatedActiveSeconds, 0);
    document.getElementById('analysisTotalDuration').textContent = formatDuration(overallSeconds);

    const uniqueActiveDays = new Set(filteredAllocations.filter(a => a.allocatedActiveSeconds > 0).map(a => a.studyDate)).size;
    const activeDayAvgSec = uniqueActiveDays > 0 ? Math.round(overallSeconds / uniqueActiveDays) : 0;
    document.getElementById('analysisActiveDayAvg').textContent = "Active Day Avg: " + formatDuration(activeDayAvgSec);

    let totalSpanSec = 0;
    filteredAllocations.forEach(a => {
      if (a.intervalStart && a.intervalEnd) {
        totalSpanSec += Math.max(0, (a.intervalEnd.getTime() - a.intervalStart.getTime()) / 1000);
      } else {
        totalSpanSec += a.allocatedActiveSeconds;
      }
    });
    const midSessionBreaks = Math.max(0, totalSpanSec - overallSeconds);
    document.getElementById('analysisMidSessionBreaks').textContent = "Mid-Session Breaks: " + formatDuration(midSessionBreaks);

    // Most active subject in current filter
    const subFilteredMap = {};
    filteredAllocations.forEach(a => {
      const sub = a.originalSession.subject;
      subFilteredMap[sub] = (subFilteredMap[sub] || 0) + a.allocatedActiveSeconds;
    });
    let mostActiveName = "None";
    let mostActiveSec = 0;
    Object.entries(subFilteredMap).forEach(([sub, sec]) => {
      if (sec > mostActiveSec) {
        mostActiveSec = sec;
        mostActiveName = sub;
      }
    });
    const mostActiveDisplay = mostActiveSec > 0 ? `${mostActiveName} (${formatDuration(mostActiveSec)})` : "None";
    document.getElementById('analysisMostActiveSubject').textContent = "Most Active: " + (mostActiveDisplay.length > 25 ? mostActiveDisplay.substring(0, 22) + "..." : mostActiveDisplay);

    // 4. Cognitive XP Card & Daily XP Ledger
    const dailyActiveSec = {};
    const dailyBreakSec = {};
    const dailyGainedXp = {};
    const dailyDeductedXp = {};
    const dailyNetXp = {};

    filteredAllocations.forEach(a => {
      const dStr = a.studyDate;
      const active = a.allocatedActiveSeconds;
      let span = active;
      if (a.intervalStart && a.intervalEnd) {
        span = Math.max(0, (a.intervalEnd.getTime() - a.intervalStart.getTime()) / 1000);
      }
      const brk = Math.max(0, span - active);

      dailyActiveSec[dStr] = (dailyActiveSec[dStr] || 0) + active;
      dailyBreakSec[dStr] = (dailyBreakSec[dStr] || 0) + brk;
    });

    let totalXpGained = 0;
    let totalXpDeducted = 0;
    let peakXp = 0;
    let peakDateStr = null;

    Object.keys(dailyActiveSec).forEach(dStr => {
      const active = dailyActiveSec[dStr];
      const brk = dailyBreakSec[dStr];
      const gained = Math.round(active / 60.0);
      const deducted = Math.round((brk / 60.0) * 0.25);
      const net = gained - deducted;

      dailyGainedXp[dStr] = gained;
      dailyDeductedXp[dStr] = deducted;
      dailyNetXp[dStr] = net;

      totalXpGained += gained;
      totalXpDeducted += deducted;

      if (peakDateStr === null || net > peakXp) {
        peakXp = net;
        peakDateStr = dStr;
      }
    });

    const totalNetXp = totalXpGained - totalXpDeducted;
    const activeDaysCount = Object.keys(dailyNetXp).length;
    const avgXpPerDay = activeDaysCount > 0 ? (totalNetXp / activeDaysCount) : 0.0;

    document.getElementById('analysisNetXp').textContent = `${totalNetXp >= 0 ? "+" : ""}${totalNetXp} XP`;
    document.getElementById('analysisXpBreakdown').textContent = `Gained: +${totalXpGained} | Breaks: -${totalXpDeducted}`;
    document.getElementById('analysisXpAnalytics').textContent = peakDateStr ? `Avg: ${avgXpPerDay.toFixed(1)}/day | Peak: ${peakXp} (${peakDateStr})` : `Avg: ${avgXpPerDay.toFixed(1)}/day | Peak: -`;

    // Populate Daily XP Table
    const dailyXpBody = document.getElementById('dailyXpAnalysisBody');
    dailyXpBody.innerHTML = '';
    const sortedDates = Object.keys(dailyNetXp).sort().reverse();
    sortedDates.forEach(dStr => {
      const dObj = new Date(dStr + "T00:00:00");
      const dayName = dObj.toLocaleDateString(undefined, { weekday: 'short' });
      const displayDate = `${dStr} (${dayName})`;
      const tr = document.createElement('tr');
      tr.innerHTML = `
        <td><b>${displayDate}</b></td>
        <td>${formatDuration(dailyActiveSec[dStr])}</td>
        <td>${formatDuration(dailyBreakSec[dStr])}</td>
        <td style="color:var(--success-color, #2e8b57);">+${dailyGainedXp[dStr]}</td>
        <td style="color:var(--danger-color, #dc3545);">-${dailyDeductedXp[dStr]}</td>
        <td><b>${dailyNetXp[dStr] >= 0 ? "+" : ""}${dailyNetXp[dStr]}</b></td>
      `;
      tr.addEventListener('dblclick', () => {
        const bMin = studyDayPrefs.effectiveBoundaryMinutes || 0;
        const matches = allSessions.filter(s =>
          allocateSessionJS(s, bMin).some(a => a.studyDate === dStr)
        );
        showSessionsDrilldown(`Sessions for ${displayDate}`, matches);
      });
      dailyXpBody.appendChild(tr);
    });

    // 5. Subject Breakdown Table (All Time)
    const allSessionsList = getSessionsForAnalysis();
    const bySubjectAllTime = {};
    allSessionsList.forEach(s => {
      bySubjectAllTime[s.subject] = (bySubjectAllTime[s.subject] || 0) + s.durationSeconds;
    });
    const subBody = document.getElementById('subjectAnalysisBody');
    subBody.innerHTML = '';
    Object.keys(bySubjectAllTime).sort().forEach(sub => {
      const sec = bySubjectAllTime[sub];
      const tr = document.createElement('tr');
      tr.innerHTML = `<td><b>${sub}</b></td><td>${formatDuration(sec)}</td>`;
      tr.addEventListener('dblclick', () => {
        const matches = allSessionsList.filter(s => s.subject.toLowerCase() === sub.toLowerCase());
        showSessionsDrilldown(`Sessions for Subject: ${sub}`, matches);
      });
      subBody.appendChild(tr);
    });

    // 6. Chapter Breakdown Table (All Time)
    const byChapterAllTime = {};
    allSessionsList.forEach(s => {
      const desc = s.description || "";
      if (desc.startsWith("Lecture: ")) {
        let chName = "Unknown Chapter";
        const chStart = desc.indexOf("Ch ");
        if (chStart !== -1) {
          const commaIdx = desc.indexOf(",", chStart);
          chName = (commaIdx !== -1) ? desc.substring(chStart, commaIdx).trim() : desc.substring(chStart).trim();
        }
        const key = `${s.subject} - ${chName}`;
        byChapterAllTime[key] = (byChapterAllTime[key] || 0) + s.durationSeconds;
      }
    });
    const chBody = document.getElementById('chapterAnalysisBody');
    chBody.innerHTML = '';
    Object.keys(byChapterAllTime).sort().forEach(key => {
      const sec = byChapterAllTime[key];
      const tr = document.createElement('tr');
      tr.innerHTML = `<td><b>${key}</b></td><td>${formatDuration(sec)}</td>`;
      tr.addEventListener('dblclick', () => {
        const matches = allSessionsList.filter(s => {
          const desc = s.description || "";
          if (!desc.startsWith("Lecture: ")) return false;
          let chName = "Unknown Chapter";
          const chStart = desc.indexOf("Ch ");
          if (chStart !== -1) {
            const commaIdx = desc.indexOf(",", chStart);
            chName = (commaIdx !== -1) ? desc.substring(chStart, commaIdx).trim() : desc.substring(chStart).trim();
          }
          return `${s.subject} - ${chName}`.toLowerCase() === key.toLowerCase();
        });
        showSessionsDrilldown(`Sessions for Chapter: ${key}`, matches);
      });
      chBody.appendChild(tr);
    });

    // 7. Activity Breakdown Table (Filtered by analysisActivitySubjectFilter)
    const actSubFilter = analysisActivitySubjectFilter ? analysisActivitySubjectFilter.value : "All Subjects";
    const revSubFilter = analysisRevisionSubjectFilter ? analysisRevisionSubjectFilter.value : "All Subjects";
    let dppSec = 0, practiceSec = 0, pyqSec = 0, revSec = 0, testSec = 0, genSec = 0;
    let dppQ = 0, practiceQ = 0, pyqQ = 0, testAskedTotal = 0;
    const byRevTopic = {};

    // 8. Questions Solved by Topic (Filtered by questionsSubjectFilter & questionsTopicFilter)
    const qSubFilter = analysisQuestionsSubjectFilter ? analysisQuestionsSubjectFilter.value : "All Subjects";
    const qTypeFilter = analysisQuestionsTopicFilter ? analysisQuestionsTopicFilter.value : "All (Practice & PYQ)";
    const byQuestionTopicDuration = {};
    const byQuestionTopicSolved = {};

    filteredSessions.forEach(s => {
      const desc = s.description || "";
      const sec = s.durationSeconds;
      const qCount = s.questionsSolved || 0;
      const matchesActSub = (actSubFilter === "All Subjects" || s.subject.toLowerCase() === actSubFilter.toLowerCase());

      if (desc.startsWith("Questions: ")) {
        const qContent = desc.substring("Questions: ".length());
        if (matchesActSub) {
          if (qContent.startsWith("DPP Questions")) {
            dppSec += sec;
            dppQ += qCount;
          } else if (qContent.startsWith("Practice Book Questions")) {
            practiceSec += sec;
            practiceQ += qCount;
          } else if (qContent.startsWith("Previous Year Questions")) {
            pyqSec += sec;
            pyqQ += qCount;
          } else {
            genSec += sec;
          }
        }

        let includeTopic = false;
        if (qTypeFilter === "All (Practice & PYQ)") {
          includeTopic = qContent.startsWith("Practice Book Questions") || qContent.startsWith("Previous Year Questions");
        } else if (qTypeFilter === "Practice Book") {
          includeTopic = qContent.startsWith("Practice Book Questions");
        } else if (qTypeFilter === "Previous Year") {
          includeTopic = qContent.startsWith("Previous Year Questions");
        }

        if (includeTopic) {
          const matchesQSub = (qSubFilter === "All Subjects" || s.subject.toLowerCase() === qSubFilter.toLowerCase());
          if (matchesQSub) {
            let content = qContent;
            const solvedIdx = content.indexOf(" (Solved:");
            if (solvedIdx !== -1) content = content.substring(0, solvedIdx);
            let qDesc = "";
            const commaIdx = content.indexOf(',');
            if (commaIdx !== -1) qDesc = content.substring(commaIdx + 1).trim();
            if (!qDesc) qDesc = "General / Unnamed";

            byQuestionTopicDuration[qDesc] = (byQuestionTopicDuration[qDesc] || 0) + sec;
            byQuestionTopicSolved[qDesc] = (byQuestionTopicSolved[qDesc] || 0) + qCount;
          }
        }
      } else if (desc.startsWith("Revision: ")) {
        if (matchesActSub) {
          revSec += sec;
        }
        const matchesRevSub = (revSubFilter === "All Subjects" || s.subject.toLowerCase() === revSubFilter.toLowerCase());
        if (matchesRevSub) {
          let topic = desc.substring("Revision: ".length()).trim();
          if (!topic) topic = "General/Unnamed";
          byRevTopic[topic] = (byRevTopic[topic] || 0) + sec;
        }
      } else if (desc.startsWith("Test: ")) {
        if (matchesActSub) {
          testSec += sec;
          const tm = parseTestMetrics(desc);
          testAskedTotal += tm.asked;
        }
      } else if (!desc.startsWith("Lecture: ")) {
        if (matchesActSub) {
          genSec += sec;
        }
      }
    });

    const actBody = document.getElementById('activityAnalysisBody');
    actBody.innerHTML = '';
    const activitiesList = [
      { name: "DPP Questions", sec: dppSec, q: dppQ },
      { name: "Practice Book Questions", sec: practiceSec, q: practiceQ },
      { name: "Previous Year Questions", sec: pyqSec, q: pyqQ },
      { name: "Revision (Total)", sec: revSec, q: 0 },
      { name: "Test Series", sec: testSec, q: testAskedTotal },
      { name: "General / Other", sec: genSec, q: 0 }
    ];
    activitiesList.forEach(item => {
      const avg = item.q > 0 ? formatAvgQTime(item.sec / item.q) : "-";
      const tr = document.createElement('tr');
      tr.innerHTML = `
        <td><b>${item.name}</b></td>
        <td>${formatDuration(item.sec)}</td>
        <td>${item.q > 0 ? item.q : "-"}</td>
        <td>${avg}</td>
      `;
      tr.addEventListener('dblclick', () => {
        const matches = filteredSessions.filter(s => {
          if (actSubFilter !== "All Subjects" && s.subject.toLowerCase() !== actSubFilter.toLowerCase()) return false;
          const desc = s.description || "";
          if (item.name === "DPP Questions") return desc.startsWith("Questions: ") && desc.substring(11).startsWith("DPP Questions");
          if (item.name === "Practice Book Questions") return desc.startsWith("Questions: ") && desc.substring(11).startsWith("Practice Book Questions");
          if (item.name === "Previous Year Questions") return desc.startsWith("Questions: ") && desc.substring(11).startsWith("Previous Year Questions");
          if (item.name === "Revision (Total)") return desc.startsWith("Revision: ");
          if (item.name === "Test Series") return desc.startsWith("Test: ");
          if (item.name === "General / Other") return !desc.startsWith("Questions: ") && !desc.startsWith("Revision: ") && !desc.startsWith("Lecture: ") && !desc.startsWith("Test: ");
          return false;
        });
        showSessionsDrilldown(`Sessions for Activity: ${item.name}`, matches);
      });
      actBody.appendChild(tr);
    });

    // Populate Revision by Topic Table
    const revBody = document.getElementById('revisionAnalysisBody');
    revBody.innerHTML = '';
    const sortedRev = Object.entries(byRevTopic).sort((a, b) => b[1] - a[1]);
    sortedRev.forEach(([topic, sec]) => {
      const tr = document.createElement('tr');
      tr.innerHTML = `<td><b>${topic}</b></td><td>${formatDuration(sec)}</td>`;
      tr.addEventListener('dblclick', () => {
        const matches = filteredSessions.filter(s => {
          if (revSubFilter !== "All Subjects" && s.subject.toLowerCase() !== revSubFilter.toLowerCase()) return false;
          const desc = s.description || "";
          if (!desc.startsWith("Revision: ")) return false;
          let t = desc.substring("Revision: ".length()).trim();
          if (!t) t = "General/Unnamed";
          return t.toLowerCase() === topic.toLowerCase();
        });
        showSessionsDrilldown(`Sessions for Revision Topic: ${topic}`, matches);
      });
      revBody.appendChild(tr);
    });

    // Populate Questions Solved by Topic Table
    const qTopicBody = document.getElementById('questionsTopicAnalysisBody');
    qTopicBody.innerHTML = '';
    const sortedQTopics = Object.entries(byQuestionTopicDuration).sort((a, b) => b[1] - a[1]);
    sortedQTopics.forEach(([topic, sec]) => {
      const solved = byQuestionTopicSolved[topic] || 0;
      const avg = solved > 0 ? formatAvgQTime(sec / solved) : "-";
      const tr = document.createElement('tr');
      tr.innerHTML = `
        <td><b>${topic}</b></td>
        <td>${formatDuration(sec)}</td>
        <td>${solved > 0 ? solved : "-"}</td>
        <td>${avg}</td>
      `;
      tr.addEventListener('dblclick', () => {
        const matches = filteredSessions.filter(s => {
          if (qSubFilter !== "All Subjects" && s.subject.toLowerCase() !== qSubFilter.toLowerCase()) return false;
          const desc = s.description || "";
          if (!desc.startsWith("Questions: ")) return false;
          const qContent = desc.substring("Questions: ".length());

          let includeType = false;
          if (qTypeFilter === "All (Practice & PYQ)") {
            includeType = qContent.startsWith("Practice Book Questions") || qContent.startsWith("Previous Year Questions");
          } else if (qTypeFilter === "Practice Book") {
            includeType = qContent.startsWith("Practice Book Questions");
          } else if (qTypeFilter === "Previous Year") {
            includeType = qContent.startsWith("Previous Year Questions");
          }
          if (!includeType) return false;

          let content = qContent;
          const solvedIdx = content.indexOf(" (Solved:");
          if (solvedIdx !== -1) content = content.substring(0, solvedIdx);
          let qDesc = "";
          const commaIdx = content.indexOf(',');
          if (commaIdx !== -1) qDesc = content.substring(commaIdx + 1).trim();
          if (!qDesc) qDesc = "General / Unnamed";
          return qDesc.toLowerCase() === topic.toLowerCase();
        });
        showSessionsDrilldown(`Sessions for Question Topic: ${topic}`, matches);
      });
      qTopicBody.appendChild(tr);
    });

    // Populate Test Series Performance Table (Separate Box)
    const testBody = document.getElementById('testAnalysisBody');
    const testSummaryEl = document.getElementById('testSummaryStats');
    if (testBody) {
      const testSubFilter = analysisTestSubjectFilter ? analysisTestSubjectFilter.value : "All Subjects";
      const testTypeFilter = analysisTestTypeFilter ? analysisTestTypeFilter.value : "All Tests";
      let testTopicFilter = analysisTestTopicFilter ? analysisTestTopicFilter.value : "All Topics";

      if (analysisTestTopicFilter) {
        const allTopicsSet = new Set();
        allSessionsList.forEach(s => {
          const d = s.description || "";
          if (d.startsWith("Test: ")) {
            const p = parseTestTypeAndName(d);
            if (p.testName && p.testName !== '-') {
              p.testName.split(/[,;]/).forEach(tok => {
                const t = tok.trim();
                if (t) allTopicsSet.add(t);
              });
            }
          }
        });
        const sortedTopics = Array.from(allTopicsSet).sort((a, b) => a.localeCompare(b));
        analysisTestTopicFilter.innerHTML = '<option value="All Topics">All Topics</option>';
        sortedTopics.forEach(t => {
          const opt = document.createElement('option');
          opt.value = t;
          opt.textContent = t;
          analysisTestTopicFilter.appendChild(opt);
        });
        if (sortedTopics.some(t => t.toLowerCase() === testTopicFilter.toLowerCase())) {
          analysisTestTopicFilter.value = sortedTopics.find(t => t.toLowerCase() === testTopicFilter.toLowerCase());
          testTopicFilter = analysisTestTopicFilter.value;
        } else {
          analysisTestTopicFilter.value = "All Topics";
          testTopicFilter = "All Topics";
        }
      }

      const testSessions = filteredSessions.filter(s => {
        const desc = s.description || "";
        if (!desc.startsWith("Test: ")) return false;
        if (testSubFilter !== "All Subjects" && s.subject.toLowerCase() !== testSubFilter.toLowerCase()) return false;
        const parsed = parseTestTypeAndName(desc);
        if (testTypeFilter !== "All Tests" && parsed.testType.toLowerCase() !== testTypeFilter.toLowerCase()) return false;
        if (testTopicFilter !== "All Topics") {
          const tokens = (parsed.testName && parsed.testName !== '-') ? parsed.testName.split(/[,;]/).map(t => t.trim().toLowerCase()) : [];
          if (!tokens.includes(testTopicFilter.toLowerCase())) return false;
        }
        return true;
      }).sort((a, b) => (b.startTime || '').localeCompare(a.startTime || ''));

      testBody.innerHTML = '';
      let sumAsked = 0, sumAttempted = 0, sumCorrect = 0, sumAccDenom = 0, sumSec = 0;
      let sumObtMarks = 0, sumTotMarks = 0, sumNegMarks = 0, anyHasMarks = false;

      testSessions.forEach(ts => {
        const parsed = parseTestTypeAndName(ts.description || '');
        const tm = parseTestMetrics(ts.description || '');
        const tSec = ts.durationSeconds || 0;
        const denom = tm.attempted > 0 ? tm.attempted : tm.asked;
        sumAsked += tm.asked;
        sumAttempted += tm.attempted;
        sumCorrect += tm.correct;
        sumAccDenom += denom;
        sumSec += tSec;
        if (tm.hasMarks) {
          sumObtMarks += tm.obtainedMarks;
          sumTotMarks += tm.totalMarks;
          sumNegMarks += tm.negativeMarks;
          anyHasMarks = true;
        }

        const accStr = denom > 0 ? `${((tm.correct * 100.0) / denom).toFixed(1)}%` : '-';
        const avgStr = denom > 0 ? formatAvgQTime(tSec / denom) : '-';
        const marksStr = tm.hasMarks
          ? (tm.totalMarks > 0 ? `${formatMarkValueJS(tm.obtainedMarks)}/${formatMarkValueJS(tm.totalMarks)}` : formatMarkValueJS(tm.obtainedMarks))
          : '-';
        const scorePctStr = (tm.hasMarks && tm.totalMarks > 0)
          ? `${((tm.obtainedMarks * 100.0) / tm.totalMarks).toFixed(1)}%`
          : '-';
        const negStr = tm.hasMarks ? formatMarkValueJS(tm.negativeMarks) : '-';
        const dateFmt = (ts.startTime || '').replace('T', ' ').substring(0, 16);

        const tr = document.createElement('tr');
        tr.innerHTML = `
          <td>${dateFmt}</td>
          <td><b>${ts.subject}</b></td>
          <td>${parsed.testType}</td>
          <td>${parsed.testName}</td>
          <td>${formatDuration(tSec)}</td>
          <td>${tm.asked > 0 ? tm.asked : '-'}</td>
          <td>${tm.attempted > 0 ? tm.attempted : '-'}</td>
          <td>${(tm.asked > 0 || tm.attempted > 0) ? tm.correct : '-'}</td>
          <td>${accStr}</td>
          <td>${marksStr}</td>
          <td>${scorePctStr}</td>
          <td>${negStr}</td>
          <td>${avgStr}</td>
        `;
        tr.addEventListener('dblclick', () => {
          showSessionsDrilldown(`Test Session Details: ${ts.subject}`, [ts]);
        });
        testBody.appendChild(tr);
      });

      if (testSummaryEl) {
        const totalAcc = sumAccDenom > 0 ? `${((sumCorrect * 100.0) / sumAccDenom).toFixed(1)}%` : '-';
        const totalAvg = sumAccDenom > 0 ? formatAvgQTime(sumSec / sumAccDenom) : '-';
        const totalMarksStr = anyHasMarks
          ? (sumTotMarks > 0
              ? `${formatMarkValueJS(sumObtMarks)}/${formatMarkValueJS(sumTotMarks)} (${((sumObtMarks * 100.0) / sumTotMarks).toFixed(1)}%)`
              : formatMarkValueJS(sumObtMarks))
          : '-';
        const totalNegStr = anyHasMarks ? formatMarkValueJS(sumNegMarks) : '-';
        testSummaryEl.textContent = `Tests Taken: ${testSessions.length} | Asked: ${sumAsked} | Attempted: ${sumAttempted} | Correct: ${sumCorrect} | Accuracy: ${totalAcc} | Marks: ${totalMarksStr} | Neg: ${totalNegStr} | Avg Time/Q: ${totalAvg}`;
      }
    }

    drawAnalysisCharts(filteredAllocations, period);
  }

  function showSessionsDrilldown(title, matchingSessions) {
    if (!drilldownSessionsModal) return;
    drilldownModalTitle.textContent = title;
    drilldownModalCount.textContent = `Recorded Sessions: ${matchingSessions.length} found`;
    drilldownSessionsBody.innerHTML = '';

    matchingSessions.forEach(s => {
      const tr = document.createElement('tr');
      const startFmt = (s.startTime || "").replace('T', ' ').substring(0, 19);
      tr.innerHTML = `
        <td>${startFmt}</td>
        <td><b>${s.subject}</b></td>
        <td>${formatDuration(s.durationSeconds)}</td>
        <td>${s.description || '-'}</td>
        <td>${s.pauseCount || 0}</td>
        <td>${(s.questionsSolved && s.questionsSolved > 0) ? s.questionsSolved : '-'}</td>
      `;
      drilldownSessionsBody.appendChild(tr);
    });

    drilldownSessionsModal.classList.remove('hidden');
  }

  // --- Insights Tab Rendering ---
  async function renderInsights() {
    try {
      const res = await fetch('/api/insights');
      const d = await res.json();

      document.getElementById('burnoutRiskVal').textContent = d.burnoutRiskPercent + '%';
      const statusEl = document.getElementById('burnoutStatusVal');
      if (d.burnoutRiskPercent >= 70) {
        statusEl.textContent = 'High Burnout Risk! Rest required.';
        statusEl.style.color = 'var(--danger-color)';
      } else if (d.burnoutRiskPercent >= 30) {
        statusEl.textContent = 'Moderate Burnout Risk. Schedule breaks.';
        statusEl.style.color = 'var(--warning-color)';
      } else {
        statusEl.textContent = 'Low Burnout Risk. Doing great!';
        statusEl.style.color = 'var(--accent-color)';
      }

      document.getElementById('prodIndexVal').textContent = d.productivityIndex + '/100';
      document.getElementById('prodProgressFill').style.width = d.productivityIndex + '%';

      // Details
      const grid = document.getElementById('insightsDetailsGrid');
      grid.innerHTML = `
        <div class="detail-row"><span class="detail-label">Total Hours Tracked:</span><span class="detail-val">${d.totalHours} hrs</span></div>
        <div class="detail-row"><span class="detail-label">Consecutive Active Days:</span><span class="detail-val">${d.consecutiveActiveDays} days</span></div>
        <div class="detail-row"><span class="detail-label">Late-Night Sessions:</span><span class="detail-val">${d.lateNightSessions} sessions</span></div>
        <div class="detail-row"><span class="detail-label">Average Break Ratio:</span><span class="detail-val">${d.avgBreakRatioPercent}%</span></div>
        <div class="detail-row"><span class="detail-label">Total Mid-Session Breaks:</span><span class="detail-val">${formatDuration(d.midSessionBreakSeconds)}</span></div>
        <div class="detail-row"><span class="detail-label">Study Efficiency:</span><span class="detail-val">${d.efficiencyPercent}%</span></div>
        <div class="detail-row"><span class="detail-label">Avg Attention Span:</span><span class="detail-val">${d.attentionSpanMin} mins</span></div>
        <div class="detail-row"><span class="detail-label">Focus Score:</span><span class="detail-val">${d.focusScore}/100</span></div>
        <div class="detail-row"><span class="detail-label">7-Day XP:</span><span class="detail-val">${d.totalNetXp} XP</span></div>
        <div class="detail-row"><span class="detail-label">Avg XP / Day:</span><span class="detail-val">${d.avgXpPerDay} XP</span></div>
      `;

      // Warnings
      const wBox = document.getElementById('warningsList');
      wBox.innerHTML = '';
      let hasWarn = false;
      if (parseFloat(d.totalHours) > 56) {
        wBox.innerHTML += `<div class="warning-item">⚠️ Extreme Load: Tracked over 56 hours this week.</div>`;
        hasWarn = true;
      }
      if (parseFloat(d.avgBreakRatioPercent) < 15) {
        wBox.innerHTML += `<div class="warning-item">⚠️ Insufficient Breaks: Break ratio is under 15%. Rest more.</div>`;
        hasWarn = true;
      }
      if (!hasWarn) {
        wBox.innerHTML = `<div class="tip-item">✓ Your tracking habits look balanced and healthy!</div>`;
      }
    } catch (e) {
      console.error(e);
    }
  }

  // --- Subjects Management ---
  function renderSubjectsList() {
    const list = document.getElementById('subjectsList');
    list.innerHTML = '';
    subjects.forEach(s => {
      const li = document.createElement('li');
      li.innerHTML = `<span>${s}</span><button class="btn-delete-item" data-name="${s}">✕</button>`;
      list.appendChild(li);
    });

    list.querySelectorAll('.btn-delete-item').forEach(b => {
      b.addEventListener('click', () => {
        const name = b.dataset.name;
        if (confirm(`Delete subject "${name}"?`)) {
          fetch(`/api/subjects?name=${encodeURIComponent(name)}`, {method: 'DELETE'}).then(async () => {
            const res = await fetch('/api/subjects');
            subjects = await res.json();
            populateSubjectDropdowns();
            renderSubjectsList();
          });
        }
      });
    });
  }

  function addSubject() {
    const input = document.getElementById('newSubjectInput');
    const name = input.value.trim();
    if (!name) return;
    fetch('/api/subjects', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({name})
    }).then(async () => {
      input.value = '';
      const res = await fetch('/api/subjects');
      subjects = await res.json();
      populateSubjectDropdowns();
      renderSubjectsList();
    });
  }

  // --- Scientific Calculator Modal (Eval-Free GATE Engine) ---
  function initCalculator() {
    const calcModal = document.getElementById('calcModal');
    const btnCalc = document.getElementById('btnCalculator');
    const btnCloseCalc = document.getElementById('btnCloseCalc');
    const calcDisplay = document.getElementById('calcDisplay');
    const calcHistory = document.getElementById('calcHistory');
    const calcMemIndicator = document.getElementById('calcMemIndicator');

    btnCalc.addEventListener('click', () => calcModal.classList.remove('hidden'));
    btnCloseCalc.addEventListener('click', () => calcModal.classList.add('hidden'));

    const OP_META = {
      ADD: { sym: '+', prec: 1, right: false },
      SUBTRACT: { sym: '-', prec: 1, right: false },
      MULTIPLY: { sym: '*', prec: 2, right: false },
      DIVIDE: { sym: '/', prec: 2, right: false },
      MOD: { sym: 'mod', prec: 2, right: false },
      PERCENT: { sym: '%', prec: 2, right: false },
      POWER: { sym: '^', prec: 3, right: true },
      YROOT: { sym: 'yroot', prec: 3, right: false },
      LOG_BASE: { sym: 'logxBasey', prec: 3, right: false }
    };

    const UNARY_SYM = {
      SIN: 'sin', COS: 'cos', TAN: 'tan', ASIN: 'asin', ACOS: 'acos', ATAN: 'atan',
      SINH: 'sinh', COSH: 'cosh', TANH: 'tanh', ASINH: 'asinh', ACOSH: 'acosh', ATANH: 'atanh',
      LN: 'ln', LOG10: 'log', LOG2: 'log2', SQRT: 'sqrt', CBRT: 'cbrt',
      FACTORIAL: 'fact', RECIPROCAL: 'recip', SQUARE: 'sqr', CUBE: 'cube',
      EXP_E: 'exp', POW10: 'pow10', ABS: 'abs'
    };

    let mode = 'INITIAL'; // INITIAL, MANTISSA, EXPONENT, RESULT, ERROR
    let angleMode = 'DEG';
    let mantissa = '0';
    let expNeg = false;
    let expDigits = '';
    let tokens = [];
    let openParens = 0;
    let lastResult = 0;
    let justEvaluated = false;
    let memoryVal = 0;
    let hasMem = false;

    function formatNum(n) {
      if (!Number.isFinite(n)) throw new Error('Overflow');
      if (Object.is(n, -0) || n === 0) return '0';
      const abs = Math.abs(n);
      if (abs > 1e308) throw new Error('Overflow');
      if (abs < 1e-323) throw new Error('Underflow');
      if (abs >= 1e16 || abs < 1e-12) {
        return n.toExponential(12).replace(/\.?0+e/, 'e');
      }
      return String(parseFloat(n.toFixed(12)));
    }

    function evalBinary(op, a, b) {
      let res;
      switch (op) {
        case 'ADD': res = a + b; break;
        case 'SUBTRACT': res = a - b; break;
        case 'MULTIPLY': res = a * b; break;
        case 'DIVIDE': if (b === 0) throw new Error('Divide by Zero'); res = a / b; break;
        case 'MOD': if (b === 0) throw new Error('Divide by Zero'); res = a % b; break;
        case 'PERCENT': res = (a * b) / 100.0; break;
        case 'POWER':
          if (a === 0 && b < 0) throw new Error('Divide by Zero');
          if (a < 0 && !Number.isInteger(b)) throw new Error('Math Error');
          res = Math.pow(a, b);
          break;
        case 'YROOT':
          if (b === 0) throw new Error('Invalid Root');
          if (a < 0) {
            if (!Number.isInteger(b) || Math.abs(b % 2) !== 1) throw new Error('Invalid Root');
            res = -Math.pow(-a, 1 / b);
          } else {
            res = Math.pow(a, 1 / b);
          }
          break;
        case 'LOG_BASE':
          if (a <= 0 || b <= 0 || b === 1) throw new Error('Invalid Logarithm');
          res = Math.log(a) / Math.log(b);
          break;
        default: throw new Error('Syntax Error');
      }
      if (Number.isNaN(res)) throw new Error('Math Error');
      if (!Number.isFinite(res)) throw new Error('Overflow');
      return res;
    }

    function evalUnary(op, x) {
      const deg = angleMode === 'DEG';
      let res;
      switch (op) {
        case 'SIN': res = deg ? Math.sin((x * Math.PI) / 180) : Math.sin(x); if (Math.abs(res) < 1e-15) res = 0; break;
        case 'COS': res = deg ? Math.cos((x * Math.PI) / 180) : Math.cos(x); if (Math.abs(res) < 1e-15) res = 0; break;
        case 'TAN':
          if (deg && Math.abs(((x % 180) + 180) % 180 - 90) < 1e-12) throw new Error('Invalid Input');
          res = deg ? Math.tan((x * Math.PI) / 180) : Math.tan(x);
          if (Math.abs(res) > 1e15) throw new Error('Invalid Input');
          if (Math.abs(res) < 1e-15) res = 0;
          break;
        case 'ASIN': if (x < -1 || x > 1) throw new Error('Invalid Input'); res = deg ? (Math.asin(x) * 180) / Math.PI : Math.asin(x); break;
        case 'ACOS': if (x < -1 || x > 1) throw new Error('Invalid Input'); res = deg ? (Math.acos(x) * 180) / Math.PI : Math.acos(x); break;
        case 'ATAN': res = deg ? (Math.atan(x) * 180) / Math.PI : Math.atan(x); break;
        case 'SINH': res = Math.sinh(x); break;
        case 'COSH': res = Math.cosh(x); break;
        case 'TANH': res = Math.tanh(x); break;
        case 'ASINH': res = Math.asinh(x); break;
        case 'ACOSH': if (x < 1) throw new Error('Math Error'); res = Math.acosh(x); break;
        case 'ATANH': if (x <= -1 || x >= 1) throw new Error('Math Error'); res = Math.atanh(x); break;
        case 'LN': if (x <= 0) throw new Error('Invalid Logarithm'); res = Math.log(x); break;
        case 'LOG10': if (x <= 0) throw new Error('Invalid Logarithm'); res = Math.log10(x); break;
        case 'LOG2': if (x <= 0) throw new Error('Invalid Logarithm'); res = Math.log2(x); break;
        case 'SQRT': if (x < 0) throw new Error('Math Error'); res = Math.sqrt(x); break;
        case 'CBRT': res = Math.cbrt(x); break;
        case 'FACTORIAL':
          if (x < 0 || !Number.isInteger(x)) throw new Error('Invalid Factorial');
          if (x > 170) throw new Error('Overflow');
          res = 1;
          for (let i = 2; i <= x; i++) res *= i;
          break;
        case 'RECIPROCAL': if (x === 0) throw new Error('Divide by Zero'); res = 1 / x; break;
        case 'SQUARE': res = x * x; break;
        case 'CUBE': res = x * x * x; break;
        case 'EXP_E': res = Math.exp(x); if (res === 0) throw new Error('Underflow'); break;
        case 'POW10': res = Math.pow(10, x); if (res === 0) throw new Error('Underflow'); break;
        case 'ABS': res = Math.abs(x); break;
        default: throw new Error('Syntax Error');
      }
      if (Number.isNaN(res)) throw new Error('Math Error');
      if (!Number.isFinite(res)) throw new Error('Overflow');
      return res;
    }

    function evalTokens(toks) {
      if (!toks.length) throw new Error('Syntax Error');
      const out = [], ops = [];
      let expectOp = true;
      for (const t of toks) {
        if (t.type === 'val') {
          if (!expectOp) throw new Error('Syntax Error');
          out.push(t);
          expectOp = false;
        } else if (t.type === 'paren' && t.open) {
          if (!expectOp) throw new Error('Syntax Error');
          ops.push(t);
          expectOp = true;
        } else if (t.type === 'paren' && !t.open) {
          if (expectOp) throw new Error('Syntax Error');
          let found = false;
          while (ops.length) {
            const top = ops.pop();
            if (top.type === 'paren' && top.open) { found = true; break; }
            out.push(top);
          }
          if (!found) throw new Error('Syntax Error');
          expectOp = false;
        } else if (t.type === 'op') {
          if (expectOp) throw new Error('Syntax Error');
          const m1 = OP_META[t.op];
          while (ops.length && ops[ops.length - 1].type === 'op') {
            const m2 = OP_META[ops[ops.length - 1].op];
            if ((!m1.right && m1.prec <= m2.prec) || (m1.right && m1.prec < m2.prec)) out.push(ops.pop());
            else break;
          }
          ops.push(t);
          expectOp = true;
        }
      }
      if (expectOp) throw new Error('Syntax Error');
      while (ops.length) {
        const top = ops.pop();
        if (top.type === 'paren') throw new Error('Syntax Error');
        out.push(top);
      }
      const st = [];
      for (const t of out) {
        if (t.type === 'val') st.push(t.val);
        else {
          const r = st.pop(), l = st.pop();
          st.push(evalBinary(t.op, l, r));
        }
      }
      return st[0];
    }

    function histText(toks) {
      return toks.map(t => t.type === 'val' ? t.text : t.type === 'op' ? OP_META[t.op].sym : (t.open ? '(' : ')')).join('');
    }

    function currentVal() {
      if (mode === 'RESULT') return lastResult;
      if (mode === 'EXPONENT') {
        const str = `${mantissa}e${expNeg ? '-' : ''}${expDigits || '0'}`;
        const v = Number(str);
        if (!Number.isFinite(v)) throw new Error('Overflow');
        return v;
      }
      const v = Number(mantissa);
      if (!Number.isFinite(v)) throw new Error('Overflow');
      return v;
    }

    function syncUI(upperText) {
      if (upperText !== undefined) calcHistory.textContent = upperText;
      if (calcMemIndicator) calcMemIndicator.textContent = hasMem ? 'M' : '';
    }

    function pressKey(key) {
      if (key === 'CLEAR') {
        mode = 'INITIAL'; mantissa = '0'; expNeg = false; expDigits = '';
        tokens = []; openParens = 0; lastResult = 0; justEvaluated = false;
        calcDisplay.value = '0'; syncUI('');
        return;
      }
      if (mode === 'ERROR') return;
      try {
        if (key.startsWith('DIGIT_')) {
          const d = key.slice(6);
          if (mode === 'RESULT') {
            if (justEvaluated || !tokens.length || tokens[tokens.length - 1].type !== 'op') { tokens = []; openParens = 0; calcHistory.textContent = ''; }
            justEvaluated = false; mantissa = d; mode = 'MANTISSA';
          } else if (mode === 'EXPONENT') {
            if (expDigits.length < 3) expDigits = expDigits === '0' ? d : expDigits + d;
            calcDisplay.value = `${mantissa}e${expNeg ? '-' : '+'}${expDigits || '0'}`;
            return;
          } else if (mode === 'INITIAL') {
            mantissa = d; mode = 'MANTISSA';
          } else {
            mantissa = (mantissa === '0') ? d : (mantissa === '-0' ? '-' + d : mantissa + d);
          }
          calcDisplay.value = mantissa;
        } else if (key === 'DECIMAL') {
          if (mode === 'EXPONENT') return;
          if (mode === 'RESULT') {
            if (justEvaluated || !tokens.length || tokens[tokens.length - 1].type !== 'op') { tokens = []; openParens = 0; calcHistory.textContent = ''; }
            justEvaluated = false; mantissa = '0.'; mode = 'MANTISSA';
          } else if (mode === 'INITIAL') {
            mantissa = '0.'; mode = 'MANTISSA';
          } else if (!mantissa.includes('.')) {
            mantissa += '.';
          }
          calcDisplay.value = mantissa;
        } else if (key === 'BACKSPACE') {
          if (mode === 'EXPONENT') {
            if (expDigits.length) {
              expDigits = expDigits.slice(0, -1);
              calcDisplay.value = `${mantissa}e${expNeg ? '-' : '+'}${expDigits || '0'}`;
            } else {
              expNeg = false; mode = 'MANTISSA'; calcDisplay.value = mantissa;
            }
          } else if (mode === 'MANTISSA') {
            mantissa = mantissa.slice(0, -1);
            if (!mantissa || mantissa === '-') { mantissa = '0'; mode = 'INITIAL'; }
            calcDisplay.value = mantissa;
          }
        } else if (key === 'NEGATE') {
          if (mode === 'EXPONENT') {
            expNeg = !expNeg;
            calcDisplay.value = `${mantissa}e${expNeg ? '-' : '+'}${expDigits || '0'}`;
          } else if (mode === 'RESULT') {
            if (lastResult !== 0) {
              lastResult = -lastResult;
              const f = formatNum(lastResult);
              mantissa = f; calcDisplay.value = f;
              if (justEvaluated) { tokens = [{ type: 'val', val: lastResult, text: f }]; justEvaluated = false; syncUI(f); }
              else if (tokens.length && tokens[tokens.length - 1].type === 'val') { tokens[tokens.length - 1] = { type: 'val', val: lastResult, text: f }; syncUI(histText(tokens)); }
            }
          } else if (mantissa !== '0') {
            mantissa = mantissa.startsWith('-') ? mantissa.slice(1) : '-' + mantissa;
            calcDisplay.value = mantissa;
          }
        } else if (key === 'EXP_SCI') {
          if (mode === 'EXPONENT') return;
          if (mode === 'RESULT') {
            if (justEvaluated || !tokens.length || tokens[tokens.length - 1].type !== 'op') { tokens = []; openParens = 0; calcHistory.textContent = ''; }
            mantissa = formatNum(lastResult);
          }
          justEvaluated = false; expNeg = false; expDigits = ''; mode = 'EXPONENT';
          calcDisplay.value = `${mantissa}e+0`;
        } else if (key === 'PI' || key === 'E' || key === 'MR') {
          if (justEvaluated || (tokens.length && tokens[tokens.length - 1].type !== 'op' && !(tokens[tokens.length - 1].type === 'paren' && tokens[tokens.length - 1].open))) {
            tokens = []; openParens = 0;
          }
          justEvaluated = false;
          lastResult = key === 'PI' ? Math.PI : key === 'E' ? Math.E : memoryVal;
          const f = formatNum(lastResult);
          mantissa = f; expNeg = false; expDigits = ''; mode = 'RESULT';
          calcDisplay.value = f; syncUI(histText(tokens));
        } else if (key === 'MC') { memoryVal = 0; hasMem = false; syncUI(); }
        else if (key === 'MS') { const v = currentVal(); memoryVal = v; hasMem = true; lastResult = v; mode = 'RESULT'; justEvaluated = true; syncUI(); }
        else if (key === 'M_PLUS') { const v = currentVal(); memoryVal += v; hasMem = true; lastResult = v; mode = 'RESULT'; justEvaluated = true; syncUI(); }
        else if (key === 'M_MINUS') { const v = currentVal(); memoryVal -= v; hasMem = true; lastResult = v; mode = 'RESULT'; justEvaluated = true; syncUI(); }
        else if (key === 'OPEN_PAREN') {
          if (justEvaluated || (tokens.length && (tokens[tokens.length - 1].type === 'val' || (tokens[tokens.length - 1].type === 'paren' && !tokens[tokens.length - 1].open)))) {
            tokens = []; openParens = 0;
          }
          justEvaluated = false; tokens.push({ type: 'paren', open: true }); openParens++;
          mantissa = '0'; expNeg = false; expDigits = ''; mode = 'INITIAL';
          syncUI(histText(tokens));
        } else if (key === 'CLOSE_PAREN') {
          if (openParens <= 0 || !tokens.length) throw new Error('Syntax Error');
          const last = tokens[tokens.length - 1];
          if (last.type === 'op' || (last.type === 'paren' && last.open)) {
            const v = currentVal();
            tokens.push({ type: 'val', val: v, text: formatNum(v) });
          }
          tokens.push({ type: 'paren', open: false }); openParens--;
          mantissa = '0'; expNeg = false; expDigits = ''; mode = 'RESULT';
          syncUI(histText(tokens));
        } else if (OP_META[key]) {
          if (justEvaluated) {
            tokens = [{ type: 'val', val: lastResult, text: formatNum(lastResult) }, { type: 'op', op: key }];
            justEvaluated = false;
          } else if (!tokens.length) {
            const v = currentVal();
            tokens.push({ type: 'val', val: v, text: formatNum(v) }, { type: 'op', op: key });
          } else {
            const last = tokens[tokens.length - 1];
            if (last.type === 'op' && (mode === 'INITIAL' || mode === 'RESULT')) {
              tokens[tokens.length - 1] = { type: 'op', op: key };
            } else if (last.type === 'op' || (last.type === 'paren' && last.open)) {
              const v = currentVal();
              tokens.push({ type: 'val', val: v, text: formatNum(v) }, { type: 'op', op: key });
            } else if (mode === 'MANTISSA' || mode === 'EXPONENT') {
              const v = currentVal();
              tokens = [{ type: 'val', val: v, text: formatNum(v) }, { type: 'op', op: key }];
              openParens = 0;
            } else {
              tokens.push({ type: 'op', op: key });
            }
          }
          mantissa = '0'; expNeg = false; expDigits = ''; mode = 'INITIAL';
          syncUI(histText(tokens));
        } else if (UNARY_SYM[key]) {
          if (justEvaluated) {
            const r = evalUnary(key, lastResult);
            const f = formatNum(r);
            tokens = [{ type: 'val', val: r, text: `${UNARY_SYM[key]}(${formatNum(lastResult)})` }];
            lastResult = r; mantissa = f; mode = 'RESULT'; justEvaluated = false;
            calcDisplay.value = f; syncUI(histText(tokens));
          } else if (tokens.length && tokens[tokens.length - 1].type === 'val' && mode === 'RESULT') {
            const prev = tokens[tokens.length - 1];
            const r = evalUnary(key, prev.val);
            const f = formatNum(r);
            tokens[tokens.length - 1] = { type: 'val', val: r, text: `${UNARY_SYM[key]}(${prev.text})` };
            lastResult = r; mantissa = f; mode = 'RESULT';
            calcDisplay.value = f; syncUI(histText(tokens));
          } else {
            const v = currentVal();
            const r = evalUnary(key, v);
            const f = formatNum(r);
            const h = `${UNARY_SYM[key]}(${formatNum(v)})`;
            if (tokens.length && (tokens[tokens.length - 1].type === 'op' || (tokens[tokens.length - 1].type === 'paren' && tokens[tokens.length - 1].open))) {
              tokens.push({ type: 'val', val: r, text: h });
            } else {
              tokens = [{ type: 'val', val: r, text: h }]; openParens = 0;
            }
            lastResult = r; mantissa = f; expNeg = false; expDigits = ''; mode = 'RESULT';
            calcDisplay.value = f; syncUI(histText(tokens));
          }
        } else if (key === 'EQUALS') {
          if (!tokens.length) {
            const v = currentVal();
            lastResult = v; const f = formatNum(v);
            mantissa = f; mode = 'RESULT'; justEvaluated = true;
            calcDisplay.value = f; syncUI(f);
            return;
          }
          const last = tokens[tokens.length - 1];
          if (last.type === 'op' || (last.type === 'paren' && last.open)) {
            const v = currentVal();
            tokens.push({ type: 'val', val: v, text: formatNum(v) });
          }
          const r = evalTokens(tokens);
          const f = formatNum(r);
          lastResult = r; mantissa = f; expNeg = false; expDigits = ''; mode = 'RESULT'; justEvaluated = true;
          calcDisplay.value = f; syncUI(histText(tokens));
        }
      } catch (err) {
        mode = 'ERROR';
        calcDisplay.value = err.message || 'Math Error';
      }
    }

    document.querySelectorAll('#calcModal .c-btn[data-key]').forEach(btn => {
      btn.addEventListener('click', () => pressKey(btn.dataset.key));
    });
    document.querySelectorAll('#calcModal input[name="calcAngleMode"]').forEach(radio => {
      radio.addEventListener('change', () => { angleMode = radio.value; });
    });
  }

  // --- Analysis Visual Charts (Day of Week, Daily Timeline & Activity Pie) ---
  function drawAnalysisCharts(filteredAllocations, period) {
    drawDayOfWeekChart(filteredAllocations);
    drawDailyTimelineChart(filteredAllocations, period);
    drawActivityPieChart(filteredAllocations);
  }

  function drawActivityPieChart(allocs) {
    const canvas = document.getElementById('activityPieChart');
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);

    const isDark = currentTheme === 'DARK' || currentTheme === 'HIGH_CONTRAST';
    const textColor = isDark ? '#ffffff' : '#333333';

    const byAct = {};
    let total = 0;
    allocs.forEach(a => {
      const s = a.originalSession || a;
      const d = s.description || '';
      let cat = 'General / Other';
      if (d.startsWith('Questions: ')) {
        const q = d.substring('Questions: '.length);
        if (q.startsWith('DPP Questions')) cat = 'DPP Questions';
        else if (q.startsWith('Practice Book Questions')) cat = 'Practice Book';
        else if (q.startsWith('Previous Year Questions')) cat = 'Previous Year';
        else cat = 'Questions';
      } else if (d.startsWith('Lecture: ')) cat = 'Lecture';
      else if (d.startsWith('Revision: ')) cat = 'Revision';
      else if (d.startsWith('Test: ')) cat = 'Test';
      const sec = a.allocatedActiveSeconds != null ? a.allocatedActiveSeconds : (s.durationSeconds || 0);
      if (sec > 0) {
        byAct[cat] = (byAct[cat] || 0) + sec;
        total += sec;
      }
    });

    const entries = Object.entries(byAct).sort((a, b) => b[1] - a[1]);
    if (total <= 0 || entries.length === 0) {
      ctx.fillStyle = textColor;
      ctx.font = '12px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('No data for this period.', w / 2, h / 2);
      return;
    }

    const palette = ['#0078d4', '#107c10', '#d83b01', '#5c2d91', '#008272', '#ffb900', '#e3008c'];
    const cx = Math.min(w * 0.28, h * 0.48) + 12;
    const cy = h / 2;
    const radius = Math.min(cx - 16, cy - 14);
    let startAngle = -Math.PI / 2;

    entries.forEach(([label, sec], idx) => {
      const sliceAngle = (sec / total) * 2 * Math.PI;
      ctx.beginPath();
      ctx.moveTo(cx, cy);
      ctx.arc(cx, cy, radius, startAngle, startAngle + sliceAngle);
      ctx.closePath();
      ctx.fillStyle = palette[idx % palette.length];
      ctx.fill();
      startAngle += sliceAngle;
    });

    // Legend
    const legX = cx + radius + 24;
    let legY = Math.max(20, cy - (entries.length * 20) / 2);
    ctx.font = '12px sans-serif';
    ctx.textAlign = 'left';
    entries.forEach(([label, sec], idx) => {
      const pct = ((sec / total) * 100).toFixed(1);
      ctx.fillStyle = palette[idx % palette.length];
      ctx.fillRect(legX, legY - 10, 12, 12);
      ctx.fillStyle = textColor;
      ctx.fillText(`${label} (${pct}%)`, legX + 18, legY);
      legY += 20;
    });
  }

  function drawDayOfWeekChart(allocs) {
    const canvas = document.getElementById('weeklyDayOfWeekChart');
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    const w = canvas.width;
    const h = canvas.height;

    ctx.clearRect(0, 0, w, h);

    const dayLabels = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
    const dayTotals = [0, 0, 0, 0, 0, 0, 0]; // Mon=0, Sun=6

    allocs.forEach(a => {
      if (!a.studyDate) return;
      const d = parseYmdToLocalDate(a.studyDate);
      const jsDay = d.getDay(); // 0 is Sunday, 1 is Monday
      const dayIdx = (jsDay === 0 ? 6 : jsDay - 1);
      dayTotals[dayIdx] += a.allocatedActiveSeconds;
    });

    let maxSec = Math.max(...dayTotals);
    if (maxSec <= 0) maxSec = 3600;

    const padLeft = 30;
    const padRight = 20;
    const padTop = 25;
    const padBottom = 25;
    const chartW = w - padLeft - padRight;
    const chartH = h - padTop - padBottom;

    // Baseline
    const isDark = currentTheme === 'DARK' || currentTheme === 'HIGH_CONTRAST';
    const textColor = isDark ? '#ffffff' : '#333333';
    const accentColor = isDark ? '#4dabf7' : '#0066cc';
    const gridColor = isDark ? '#444444' : '#e0e0e0';

    ctx.strokeStyle = gridColor;
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(padLeft, h - padBottom);
    ctx.lineTo(w - padRight, h - padBottom);
    ctx.stroke();

    const barGap = 10;
    const numBars = 7;
    const barW = (chartW - (barGap * (numBars - 1))) / numBars;

    for (let i = 0; i < numBars; i++) {
      const sec = dayTotals[i];
      const ratio = sec / maxSec;
      const barH = ratio * chartH;
      const x = padLeft + i * (barW + barGap);
      const y = h - padBottom - barH;

      if (sec > 0) {
        const grad = ctx.createLinearGradient(x, y, x, y + barH);
        grad.addColorStop(0, accentColor);
        grad.addColorStop(1, isDark ? 'rgba(77, 171, 247, 0.25)' : 'rgba(0, 102, 204, 0.25)');
        ctx.fillStyle = grad;
        ctx.beginPath();
        ctx.roundRect(x, y, barW, barH, [4, 4, 0, 0]);
        ctx.fill();

        // Hours text above bar
        const hrs = (sec / 3600).toFixed(1) + 'h';
        ctx.fillStyle = textColor;
        ctx.font = 'bold 10px sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText(hrs, x + barW / 2, y - 5);
      }

      // Day label
      ctx.fillStyle = textColor;
      ctx.font = '11px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(dayLabels[i], x + barW / 2, h - padBottom + 16);
    }
  }

  function drawDailyTimelineChart(sess, period) {
    const canvas = document.getElementById('dailyTimelineChart');
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    const w = canvas.width;
    const h = canvas.height;

    ctx.clearRect(0, 0, w, h);

    const isDark = currentTheme === 'DARK' || currentTheme === 'HIGH_CONTRAST';
    const textColor = isDark ? '#ffffff' : '#333333';
    const gridColor = isDark ? '#444444' : '#e0e0e0';
    const accentColor = isDark ? '#4dabf7' : '#0066cc';

    // 24 hour blocks
    const padLeft = 30;
    const padRight = 20;
    const padTop = 30;
    const padBottom = 25;
    const chartW = w - padLeft - padRight;
    const chartH = h - padTop - padBottom;

    // Grid baseline
    ctx.strokeStyle = gridColor;
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(padLeft, h - padBottom);
    ctx.lineTo(w - padRight, h - padBottom);
    ctx.stroke();

    // Hour markers starting at study-day boundary (every 3 hours)
    const bMin = studyDayPrefs.effectiveBoundaryMinutes || 0;
    ctx.fillStyle = textColor;
    ctx.font = '10px sans-serif';
    ctx.textAlign = 'center';

    for (let hr = 0; hr <= 24; hr += 3) {
      const x = padLeft + (hr / 24.0) * chartW;
      const actualMin = (bMin + hr * 60) % 1440;
      const lbl = `${pad2(Math.floor(actualMin / 60))}:${pad2(actualMin % 60)}`;
      ctx.fillText(lbl, x, h - padBottom + 14);
      ctx.beginPath();
      ctx.moveTo(x, h - padBottom);
      ctx.lineTo(x, h - padBottom + 4);
      ctx.stroke();
    }

    // Accumulate study intensity per 15-minute slice relative to study-day boundary (96 slices)
    const slices = new Array(96).fill(0);
    sess.forEach(a => {
      if (!a.intervalStart || !a.intervalEnd || !a.studyDate) return;
      const dayStart = getStudyDayStartDate(a.studyDate, bMin);
      const startOffsetMin = Math.max(0, (a.intervalStart.getTime() - dayStart.getTime()) / 60000);
      let durMin = (a.allocatedActiveSeconds || 0) / 60;
      if (durMin <= 0) durMin = Math.max(1, (a.intervalEnd.getTime() - a.intervalStart.getTime()) / 60000);

      const sliceStart = Math.floor(startOffsetMin / 15);
      const sliceCount = Math.max(1, Math.ceil(durMin / 15));

      for (let i = sliceStart; i < sliceStart + sliceCount && i < 96; i++) {
        slices[i] += durMin;
      }
    });

    const maxSlice = Math.max(...slices);
    if (maxSlice <= 0) {
      ctx.fillStyle = textColor;
      ctx.font = 'italic 12px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText("No sessions in this period", w / 2, h / 2);
      return;
    }

    const sliceW = chartW / 96.0;
    for (let i = 0; i < 96; i++) {
      if (slices[i] > 0) {
        const ratio = Math.min(1.0, slices[i] / maxSlice);
        const barH = Math.max(3, ratio * chartH);
        const x = padLeft + i * sliceW;
        const y = h - padBottom - barH;

        ctx.fillStyle = accentColor;
        ctx.fillRect(x, y, Math.max(1, sliceW - 0.5), barH);
      }
    }
  }

  // --- Logs Actions (Resume, Edit, Clear All, Custom Export) ---
  function initLogsActions() {
    const btnResume = document.getElementById('btnResumeSelectedLog');
    const btnEdit = document.getElementById('btnEditSelectedLog');
    const btnClear = document.getElementById('btnClearAllLogs');
    const btnCustom = document.getElementById('btnExportCustom');

    // Modals
    const editModal = document.getElementById('editSessionModal');
    const btnCloseEditModal = document.getElementById('btnCloseEditModal');
    const btnCancelEditSession = document.getElementById('btnCancelEditSession');
    const btnSaveEditSession = document.getElementById('btnSaveEditSession');

    const customExportModal = document.getElementById('customExportModal');
    const btnCloseCustomExport = document.getElementById('btnCloseCustomExport');
    const btnCancelCustomExport = document.getElementById('btnCancelCustomExport');
    const btnConfirmCustomExport = document.getElementById('btnConfirmCustomExport');

    if (btnResume) {
      btnResume.addEventListener('click', () => {
        if (swStarted || timerStarted) {
          alert("A tracking session is currently active. Please stop or reset your current session before resuming a past log.");
          return;
        }
        if (selectedSessionIndex === null) {
          alert("Please click on a session record in the table first to select it.");
          return;
        }
        const s = sessions.find(item => item.index === selectedSessionIndex);
        if (!s) return;
        resumeSession(s);
      });
    }

    if (btnEdit) {
      btnEdit.addEventListener('click', () => {
        if (selectedSessionIndex === null) {
          alert("Please click on a session record in the table first to select it.");
          return;
        }
        const s = sessions.find(item => item.index === selectedSessionIndex);
        if (!s) return;
        openEditSessionModal(s);
      });
    }

    if (btnClear) {
      btnClear.addEventListener('click', () => {
        if (confirm("Are you sure you want to permanently clear ALL logged study sessions?\nThis action cannot be undone!")) {
          fetch('/api/sessions?all=true', {method: 'DELETE'}).then(async () => {
            const res = await fetch('/api/sessions');
            sessions = await res.json();
            selectedSessionIndex = null;
            renderLogs();
            updateGoalWidget();
            alert("All session logs have been cleared.");
          });
        }
      });
    }

    // Edit Modal controls
    if (btnCloseEditModal) btnCloseEditModal.addEventListener('click', () => editModal.classList.add('hidden'));
    if (btnCancelEditSession) btnCancelEditSession.addEventListener('click', () => editModal.classList.add('hidden'));

    if (btnSaveEditSession) {
      btnSaveEditSession.addEventListener('click', (e) => {
        e.preventDefault();
        const idx = document.getElementById('editSessionIndex').value;
        const payload = {
          subject: document.getElementById('editSessionSubject').value,
          type: document.getElementById('editSessionType').value,
          description: document.getElementById('editSessionDesc').value,
          startTime: document.getElementById('editSessionStart').value,
          endTime: document.getElementById('editSessionEnd').value,
          durationSeconds: document.getElementById('editSessionDuration').value,
          pauseCount: document.getElementById('editSessionPauses').value || '0',
          questionsSolved: document.getElementById('editSessionQuestions').value || '0'
        };

        fetch(`/api/sessions?index=${idx}`, {
          method: 'PUT',
          headers: {'Content-Type': 'application/json'},
          body: JSON.stringify(payload)
        }).then(async res => {
          if (res.ok) {
            editModal.classList.add('hidden');
            const r = await fetch('/api/sessions');
            sessions = await r.json();
            renderLogs();
            updateGoalWidget();
          } else {
            alert("Error saving edited session.");
          }
        });
      });
    }

    // Custom Export controls
    if (btnCustom) {
      btnCustom.addEventListener('click', () => {
        const today = getCurrentStudyDateStr();
        document.getElementById('exportStartDate').value = today;
        document.getElementById('exportEndDate').value = today;
        customExportModal.classList.remove('hidden');
      });
    }
    if (btnCloseCustomExport) btnCloseCustomExport.addEventListener('click', () => customExportModal.classList.add('hidden'));
    if (btnCancelCustomExport) btnCancelCustomExport.addEventListener('click', () => customExportModal.classList.add('hidden'));
    if (btnConfirmCustomExport) {
      btnConfirmCustomExport.addEventListener('click', () => {
        const start = document.getElementById('exportStartDate').value;
        const end = document.getElementById('exportEndDate').value;
        if (!start || !end) {
          alert("Please choose both start and end dates.");
          return;
        }
        customExportModal.classList.add('hidden');
        window.location.href = `/api/export?period=custom&start=${encodeURIComponent(start)}&end=${encodeURIComponent(end)}`;
      });
    }
  }

  function openEditSessionModal(s) {
    const editModal = document.getElementById('editSessionModal');
    if (!editModal) return;

    // Populate subject select in edit modal
    const editSubSelect = document.getElementById('editSessionSubject');
    editSubSelect.innerHTML = '';
    subjects.forEach(sub => {
      const opt = document.createElement('option');
      opt.value = sub;
      opt.textContent = sub;
      editSubSelect.appendChild(opt);
    });

    document.getElementById('editSessionIndex').value = s.index;
    editSubSelect.value = s.subject;
    document.getElementById('editSessionType').value = s.type;
    document.getElementById('editSessionDesc').value = s.description || '';
    document.getElementById('editSessionStart').value = (s.startTime || '').substring(0, 19);
    document.getElementById('editSessionEnd').value = (s.endTime || '').substring(0, 19);
    document.getElementById('editSessionDuration').value = s.durationSeconds;
    document.getElementById('editSessionPauses').value = s.pauseCount || 0;
    document.getElementById('editSessionQuestions').value = s.questionsSolved || 0;

    editModal.classList.remove('hidden');
  }

  function applyStopwatchDescription(subject, desc) {
    desc = desc || '';
    if (desc.startsWith("Questions: ")) {
      swActivityType.value = "Questions";
      swGeneralGroup.classList.add('hidden');
      swQuestionsGroup.classList.remove('hidden');
      swLectureGroup.classList.add('hidden');
      swRevisionGroup.classList.add('hidden');
      if (swTestGroup) swTestGroup.classList.add('hidden');

      const content = desc.substring("Questions: ".length());
      const commaIdx = content.indexOf(',');
      let qType = content;
      let qDesc = '';
      if (commaIdx !== -1) {
        qType = content.substring(0, commaIdx).trim();
        qDesc = content.substring(commaIdx + 1).trim();
        const solvedIdx = qDesc.indexOf(' (Solved:');
        if (solvedIdx !== -1) qDesc = qDesc.substring(0, solvedIdx).trim();
      }
      swQuestionType.value = qType;
      loadQuestionTopics(qType, subject).then(() => {
        if (qDesc) swQuestionTopic.value = qDesc;
      });
    } else if (desc.startsWith("Lecture: ")) {
      swActivityType.value = "Lecture";
      swGeneralGroup.classList.add('hidden');
      swQuestionsGroup.classList.add('hidden');
      swLectureGroup.classList.remove('hidden');
      swRevisionGroup.classList.add('hidden');
      if (swTestGroup) swTestGroup.classList.add('hidden');

      const content = desc.substring("Lecture: ".length());
      const commaIdx = content.indexOf(',');
      let ch = '', lec = '';
      if (commaIdx !== -1) {
        const chPart = content.substring(0, commaIdx).trim();
        const lecPart = content.substring(commaIdx + 1).trim();
        if (chPart.startsWith("Ch ")) ch = chPart.substring(3).trim();
        if (lecPart.startsWith("Lec ")) lec = lecPart.substring(4).trim();
      }
      swLectureChapter.value = ch;
      swLectureNum.value = lec;
    } else if (desc.startsWith("Revision: ")) {
      swActivityType.value = "Revision";
      swGeneralGroup.classList.add('hidden');
      swQuestionsGroup.classList.add('hidden');
      swLectureGroup.classList.add('hidden');
      swRevisionGroup.classList.remove('hidden');
      if (swTestGroup) swTestGroup.classList.add('hidden');
      const rTopic = desc.substring("Revision: ".length()).trim();
      loadRevisionTopics(subject).then(() => {
        if (rTopic) swRevisionTopic.value = rTopic;
      });
    } else if (desc.startsWith("Test: ")) {
      swActivityType.value = "Test";
      swGeneralGroup.classList.add('hidden');
      swQuestionsGroup.classList.add('hidden');
      swLectureGroup.classList.add('hidden');
      swRevisionGroup.classList.add('hidden');
      if (swTestGroup) swTestGroup.classList.remove('hidden');
      const parsed = parseTestTypeAndName(desc);
      if (swTestType) swTestType.value = parsed.testType;
      if (swTestName) swTestName.value = parsed.testName === '-' ? '' : parsed.testName;
      if (isMultiSubjectTestModeJS()) {
        setSwMultiSubjectsFromString(subject);
      }
      updateSwTestFieldVisibility();
    } else {
      swActivityType.value = "General";
      swGeneralGroup.classList.remove('hidden');
      swQuestionsGroup.classList.add('hidden');
      swLectureGroup.classList.add('hidden');
      swRevisionGroup.classList.add('hidden');
      if (swTestGroup) swTestGroup.classList.add('hidden');
      swActivityDetail.value = desc;
      updateSwTestFieldVisibility();
    }
  }

  function resumeSession(s) {
    resumedSession = s;
    const subject = s.subject;
    const durStr = formatDuration(s.durationSeconds);

    if (s.type === 'STOPWATCH') {
      document.querySelector('[data-tab="stopwatch"]').click();
      if (!subjects.includes(subject)) {
        subjects.push(subject);
        populateSubjectDropdowns();
      }
      swSubject.value = subject;
      swSubjectDisplay.textContent = 'Subject: ' + subject;

      applyStopwatchDescription(subject, s.description || '');

      const startDt = s.startTime ? new Date(s.startTime) : new Date();
      const endDt = s.endTime ? new Date(s.endTime) : null;
      const nowDt = new Date();
      const offlineGapMs = (endDt && nowDt > endDt) ? (nowDt.getTime() - endDt.getTime()) : 0;
      swStartTime = new Date(startDt.getTime() + offlineGapMs);
      swElapsedSec = s.durationSeconds;
      swPauses = 0;
      swStarted = true;
      swRunning = false;
      swClock.textContent = durStr;
      btnSwStart.disabled = false;
      btnSwPause.disabled = false;
      btnSwPause.textContent = 'Resume';
      btnSwStop.disabled = false;
      btnSwReset.disabled = false;
      setInputsDisabled(true);
      persistActiveSession();
    } else {
      document.querySelector('[data-tab="timer"]').click();
      if (!subjects.includes(subject)) {
        subjects.push(subject);
        populateSubjectDropdowns();
      }
      timerSubject.value = subject;
      timerSubjectDisplay.textContent = 'Subject: ' + subject;

      const startDt = s.startTime ? new Date(s.startTime) : new Date();
      const endDt = s.endTime ? new Date(s.endTime) : null;
      const nowDt = new Date();
      const offlineGapMs = (endDt && nowDt > endDt) ? (nowDt.getTime() - endDt.getTime()) : 0;
      timerStartTime = new Date(startDt.getTime() + offlineGapMs);
      timerTotalSec = s.durationSeconds;
      timerRemainingSec = s.durationSeconds;
      timerPauses = 0;
      timerStarted = true;
      timerRunning = false;
      timerClock.textContent = durStr;
      btnTimerStart.disabled = false;
      btnTimerPause.disabled = false;
      btnTimerPause.textContent = 'Resume';
      btnTimerStop.disabled = false;
      btnTimerReset.disabled = false;
      timerSubject.disabled = true;
      timerInputsGroup.classList.add('hidden');
      persistActiveSession();
    }
  }

  // --- Keyboard Shortcuts Help (F1) & Global Shortcuts ---
  function initShortcuts() {
    const shortcutsModal = document.getElementById('shortcutsModal');
    const btnShortcuts = document.getElementById('btnShortcuts');
    const btnCloseShortcuts = document.getElementById('btnCloseShortcuts');
    const btnDismissShortcuts = document.getElementById('btnDismissShortcuts');

    if (btnShortcuts) btnShortcuts.addEventListener('click', () => shortcutsModal.classList.remove('hidden'));
    if (btnCloseShortcuts) btnCloseShortcuts.addEventListener('click', () => shortcutsModal.classList.add('hidden'));
    if (btnDismissShortcuts) btnDismissShortcuts.addEventListener('click', () => shortcutsModal.classList.add('hidden'));

    window.addEventListener('keydown', (e) => {
      // F1 help
      if (e.key === 'F1') {
        e.preventDefault();
        shortcutsModal.classList.remove('hidden');
        return;
      }

      // Esc closes modals
      if (e.key === 'Escape') {
        document.querySelectorAll('.modal-overlay').forEach(m => m.classList.add('hidden'));
        return;
      }

      // Ignore typing in inputs or textareas
      const tag = (e.target.tagName || '').toLowerCase();
      if (tag === 'input' || tag === 'textarea' || tag === 'select') return;

      // Space: Start/Pause active
      if (e.code === 'Space') {
        e.preventDefault();
        const activeTab = document.querySelector('.tab-btn.active')?.dataset.tab;
        if (activeTab === 'stopwatch') {
          if (!swStarted) startStopwatch();
          else togglePauseStopwatch();
        } else if (activeTab === 'timer') {
          if (!timerStarted) startTimer();
          else togglePauseTimer();
        }
      }

      // Alt + S: Stop
      if (e.altKey && (e.key === 's' || e.key === 'S')) {
        e.preventDefault();
        const activeTab = document.querySelector('.tab-btn.active')?.dataset.tab;
        if (activeTab === 'stopwatch') stopStopwatch();
        else if (activeTab === 'timer') stopTimer();
      }

      // Alt + R: Reset
      if (e.altKey && (e.key === 'r' || e.key === 'R')) {
        e.preventDefault();
        const activeTab = document.querySelector('.tab-btn.active')?.dataset.tab;
        if (activeTab === 'stopwatch') resetStopwatch();
        else if (activeTab === 'timer') resetTimer();
      }

      // Alt + 1..7: Switch Tabs
      if (e.altKey && e.key >= '1' && e.key <= '7') {
        e.preventDefault();
        const tabList = ['stopwatch', 'timer', 'logs', 'analysis', 'insights', 'subjects', 'ai'];
        const targetTab = tabList[parseInt(e.key) - 1];
        if (targetTab) {
          const btn = document.querySelector(`[data-tab="${targetTab}"]`);
          if (btn) btn.click();
        }
      }
    });
  }

  // --- Daily Goal Modal ---
  function initGoalModal() {
    const goalWidget = document.getElementById('goalWidget');
    const btnSetGoal = document.getElementById('btnSetGoal');
    const goalModal = document.getElementById('setGoalModal');
    const btnCloseGoalModal = document.getElementById('btnCloseGoalModal');
    const btnCancelGoal = document.getElementById('btnCancelGoal');
    const btnSaveGoal = document.getElementById('btnSaveGoal');
    const goalHoursInput = document.getElementById('goalHoursInput');
    const goalMinutesInput = document.getElementById('goalMinutesInput');

    function openGoalModal() {
      goalHoursInput.value = Math.floor(dailyGoalMinutes / 60);
      goalMinutesInput.value = dailyGoalMinutes % 60;
      goalModal.classList.remove('hidden');
    }

    if (goalWidget) goalWidget.addEventListener('click', openGoalModal);
    if (btnSetGoal) btnSetGoal.addEventListener('click', openGoalModal);
    if (btnCloseGoalModal) btnCloseGoalModal.addEventListener('click', () => goalModal.classList.add('hidden'));
    if (btnCancelGoal) btnCancelGoal.addEventListener('click', () => goalModal.classList.add('hidden'));

    if (btnSaveGoal) {
      btnSaveGoal.addEventListener('click', () => {
        const hrs = parseInt(goalHoursInput.value) || 0;
        const mins = parseInt(goalMinutesInput.value) || 0;
        const total = hrs * 60 + mins;
        if (total <= 0) {
          alert("Please enter a valid goal greater than 0 minutes.");
          return;
        }
        fetch('/api/goal', {
          method: 'POST',
          headers: {'Content-Type': 'application/json'},
          body: JSON.stringify({dailyGoalMinutes: total})
        }).then(async () => {
          dailyGoalMinutes = total;
          goalModal.classList.add('hidden');
          updateGoalWidget();
          if (document.querySelector('[data-tab="analysis"].active')) {
            renderAnalysis();
          }
        });
      });
    }
  }

  // --- AI Study Coach Tab Controller ---
  function initAiCoach() {
    const modelSelect = document.getElementById('aiModelSelect');
    const btnConfigureKey = document.getElementById('btnAiConfigureKey');
    const btnClearHistory = document.getElementById('btnAiClearHistory');
    const btnSend = document.getElementById('btnAiSendMessage');
    const msgInput = document.getElementById('aiMessageInput');
    const chips = document.querySelectorAll('.ai-chip');

    const keyModal = document.getElementById('aiKeyModal');
    const btnCloseAiKeyModal = document.getElementById('btnCloseAiKeyModal');
    const btnCancelAiKey = document.getElementById('btnCancelAiKey');
    const btnSaveAiKey = document.getElementById('btnSaveAiKey');
    const keyInput = document.getElementById('aiApiKeyInput');

    // Load configured model
    fetch('/api/ai/model').then(r => r.json()).then(d => {
      if (d.model && modelSelect) {
        modelSelect.value = d.model;
      }
    }).catch(e => console.error(e));

    if (modelSelect) {
      modelSelect.addEventListener('change', () => {
        fetch('/api/ai/model', {
          method: 'POST',
          headers: {'Content-Type': 'application/json'},
          body: JSON.stringify({model: modelSelect.value})
        });
      });
    }

    if (btnConfigureKey) {
      btnConfigureKey.addEventListener('click', () => {
        keyInput.value = '';
        keyModal.classList.remove('hidden');
      });
    }

    if (btnCloseAiKeyModal) btnCloseAiKeyModal.addEventListener('click', () => keyModal.classList.add('hidden'));
    if (btnCancelAiKey) btnCancelAiKey.addEventListener('click', () => keyModal.classList.add('hidden'));

    if (btnSaveAiKey) {
      btnSaveAiKey.addEventListener('click', () => {
        const val = keyInput.value.trim();
        fetch('/api/ai/key', {
          method: 'POST',
          headers: {'Content-Type': 'application/json'},
          body: JSON.stringify({key: val})
        }).then(() => {
          keyModal.classList.add('hidden');
          alert("OpenRouter API Key saved successfully.");
        });
      });
    }

    if (btnClearHistory) {
      btnClearHistory.addEventListener('click', () => {
        if (confirm("Clear all AI coaching chat history?")) {
          fetch('/api/ai/clear-chat', {method: 'POST'}).then(() => {
            loadAiChat();
          });
        }
      });
    }

    if (btnSend) {
      btnSend.addEventListener('click', sendAiMessage);
    }

    if (msgInput) {
      msgInput.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' && !e.shiftKey) {
          e.preventDefault();
          sendAiMessage();
        }
      });
    }

    chips.forEach(chip => {
      chip.addEventListener('click', () => {
        const prompt = chip.dataset.prompt;
        if (msgInput && prompt) {
          msgInput.value = prompt;
          sendAiMessage();
        }
      });
    });
  }

  function loadAiChat() {
    const container = document.getElementById('aiChatMessages');
    if (!container) return;

    fetch('/api/ai/chat').then(r => r.json()).then(history => {
      container.innerHTML = '';
      if (!history || history.length === 0) {
        container.innerHTML = `
          <div style="text-align: center; color: var(--text-muted); margin: auto; padding: 20px;">
            <h3>👋 Welcome to your AI Study Coach!</h3>
            <p style="margin-top: 8px; font-size: 13px;">Ask me anything about your study patterns, revision schedules, or burnout prevention.<br>Select a suggestion chip above or type your question below.</p>
          </div>
        `;
        return;
      }
      history.forEach(turn => {
        appendChatMessage(turn.role, turn.content);
      });
      container.scrollTop = container.scrollHeight;
    }).catch(e => console.error(e));
  }

  function appendChatMessage(role, text) {
    const container = document.getElementById('aiChatMessages');
    if (!container) return;

    const bubble = document.createElement('div');
    bubble.className = `ai-bubble ${role}`;

    if (role === 'assistant') {
      bubble.innerHTML = renderMarkdownSimple(text);
    } else {
      bubble.textContent = text;
    }
    container.appendChild(bubble);
    container.scrollTop = container.scrollHeight;
  }

  function sendAiMessage() {
    const msgInput = document.getElementById('aiMessageInput');
    const btnSend = document.getElementById('btnAiSendMessage');
    const statusBar = document.getElementById('aiStatusBar');
    const msg = msgInput.value.trim();
    if (!msg) return;

    // Check if welcome screen is showing
    const container = document.getElementById('aiChatMessages');
    if (container && container.querySelector('h3')) {
      container.innerHTML = '';
    }

    appendChatMessage('user', msg);
    msgInput.value = '';
    msgInput.disabled = true;
    btnSend.disabled = true;
    statusBar.textContent = 'Thinking... analyzing local study logs...';

    fetch('/api/ai/chat', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({message: msg})
    }).then(async res => {
      const data = await res.json();
      statusBar.textContent = '';
      msgInput.disabled = false;
      btnSend.disabled = false;
      msgInput.focus();

      if (res.ok && data.reply) {
        appendChatMessage('assistant', data.reply);
      } else {
        const err = data.error || "Unable to get response from AI coach.";
        appendChatMessage('assistant', `⚠️ **Error**: ${err}`);
      }
    }).catch(err => {
      statusBar.textContent = '';
      msgInput.disabled = false;
      btnSend.disabled = false;
      appendChatMessage('assistant', `⚠️ **Connection Error**: ${err.message}`);
    });
  }

  function renderMarkdownSimple(md) {
    if (!md) return '';
    let html = md
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/```([\s\S]*?)```/g, '<pre><code>$1</code></pre>')
      .replace(/`([^`]+)`/g, '<code>$1</code>')
      .replace(/\*\*([^*]+)\*\*/g, '<b>$1</b>')
      .replace(/\*([^*]+)\*/g, '<i>$1</i>')
      .replace(/^### (.*$)/gim, '<div style="font-size:14px;font-weight:700;margin:6px 0 2px;">$1</div>')
      .replace(/^## (.*$)/gim, '<div style="font-size:15px;font-weight:700;margin:8px 0 3px;">$1</div>')
      .replace(/^# (.*$)/gim, '<div style="font-size:16px;font-weight:700;margin:10px 0 4px;">$1</div>')
      .replace(/^\s*[-*]\s+(.*$)/gim, '<li style="margin-left:16px;">$1</li>')
      .replace(/\n\n/g, '<br><br>')
      .replace(/\n/g, '<br>');
    return html;
  }

  // --- Utilities ---
  function formatDuration(sec) {
    if (sec < 0) sec = 0;
    const h = Math.floor(sec / 3600);
    const m = Math.floor((sec % 3600) / 60);
    const s = sec % 60;
    const pad = (n) => String(n).padStart(2, '0');
    return `${pad(h)}:${pad(m)}:${pad(s)}`;
  }

  function formatAvgQTime(sec) {
    const m = Math.floor(sec / 60);
    const s = Math.round(sec % 60);
    if (m === 0) return `${s}s`;
    return `${m}m ${s}s`;
  }

  // --- Apple-Style Reminders Dashboard Implementation ---
  let remindersData = [];
  let currentReminderFilter = 'TODAY';
  let editingReminderId = null;

  function initReminders() {
    const remCards = document.querySelectorAll('.rem-card');
    remCards.forEach(card => {
      card.addEventListener('click', () => {
        remCards.forEach(c => c.classList.remove('active'));
        card.classList.add('active');
        currentReminderFilter = card.dataset.filter;
        renderRemindersList();
      });
    });

    const btnOpenModal = document.getElementById('btnOpenNewReminderModal');
    const modal = document.getElementById('reminderModal');
    const btnCloseModal = document.getElementById('btnCloseReminderModal');
    const btnCancelModal = document.getElementById('btnCancelReminderModal');
    const btnSaveModal = document.getElementById('btnSaveReminderModal');

    if (btnOpenModal) {
      btnOpenModal.addEventListener('click', () => {
        openReminderModal(null);
      });
    }

    if (btnCloseModal) btnCloseModal.addEventListener('click', () => modal.classList.add('hidden'));
    if (btnCancelModal) btnCancelModal.addEventListener('click', () => modal.classList.add('hidden'));

    if (btnSaveModal) {
      btnSaveModal.addEventListener('click', saveReminderFromModal);
    }
  }

  async function loadReminders() {
    try {
      const res = await fetch('/api/reminders');
      if (res.ok) {
        remindersData = await res.json();
        updateReminderBadges();
        renderRemindersList();
      }
    } catch (e) {
      console.error('Failed to load reminders', e);
    }
  }

  function updateReminderBadges() {
    const todayStr = new Date().toISOString().split('T')[0];
    const today = remindersData.filter(r => !r.completed && (r.dueDate === todayStr || (r.dueDate && r.dueDate < todayStr))).length;
    const sched = remindersData.filter(r => !r.completed && r.dueDate).length;
    const all = remindersData.filter(r => !r.completed).length;
    const flagged = remindersData.filter(r => !r.completed && r.flagged).length;
    const comp = remindersData.filter(r => r.completed).length;

    const elToday = document.getElementById('remCountToday');
    const elSched = document.getElementById('remCountScheduled');
    const elAll = document.getElementById('remCountAll');
    const elFlag = document.getElementById('remCountFlagged');
    const elComp = document.getElementById('remCountCompleted');

    if (elToday) elToday.textContent = today;
    if (elSched) elSched.textContent = sched;
    if (elAll) elAll.textContent = all;
    if (elFlag) elFlag.textContent = flagged;
    if (elComp) elComp.textContent = comp;
  }

  function renderRemindersList() {
    const wrapper = document.getElementById('remindersListWrapper');
    const heading = document.getElementById('remindersViewHeading');
    const countText = document.getElementById('remindersViewCount');
    if (!wrapper) return;

    const todayStr = new Date().toISOString().split('T')[0];
    let filtered = [];

    switch (currentReminderFilter) {
      case 'TODAY':
        heading.textContent = 'Today';
        filtered = remindersData.filter(r => !r.completed && (r.dueDate === todayStr || (r.dueDate && r.dueDate < todayStr)));
        break;
      case 'SCHEDULED':
        heading.textContent = 'Scheduled';
        filtered = remindersData.filter(r => !r.completed && r.dueDate);
        break;
      case 'FLAGGED':
        heading.textContent = 'Flagged';
        filtered = remindersData.filter(r => !r.completed && r.flagged);
        break;
      case 'COMPLETED':
        heading.textContent = 'Completed';
        filtered = remindersData.filter(r => r.completed);
        break;
      case 'ALL':
      default:
        heading.textContent = 'All Reminders';
        filtered = remindersData.filter(r => !r.completed);
        break;
    }

    countText.textContent = `${filtered.length} ${filtered.length === 1 ? 'Reminder' : 'Reminders'}`;
    wrapper.innerHTML = '';

    if (filtered.length === 0) {
      wrapper.innerHTML = `
        <div class="rem-empty-box">
          <div class="rem-empty-icon">✨</div>
          <div class="rem-empty-title">No Reminders in ${heading.textContent}</div>
          <p class="text-muted">Click "+ New Reminder" above to add study tasks.</p>
        </div>
      `;
      return;
    }

    // When in TODAY view: group by Day Periods
    if (currentReminderFilter === 'TODAY') {
      const periods = [
        { key: 'MORNING', label: '☀️ Morning (09:00 AM)' },
        { key: 'AFTERNOON', label: '🌤️ Afternoon (02:00 PM)' },
        { key: 'EVENING', label: '🌙 Evening (07:00 PM)' },
        { key: 'NIGHT', label: '🌌 Night (09:30 PM)' },
        { key: 'ALL_DAY', label: '📋 Any Time / All Day' }
      ];

      periods.forEach(p => {
        const groupItems = filtered.filter(item => (item.period || 'ALL_DAY') === p.key);
        if (groupItems.length > 0) {
          const groupEl = document.createElement('div');
          groupEl.className = 'rem-period-group';
          groupEl.innerHTML = `
            <div class="rem-period-heading">${p.label} <span class="text-muted">(${groupItems.length})</span></div>
            <div class="rem-period-box"></div>
          `;
          const box = groupEl.querySelector('.rem-period-box');
          groupItems.forEach(item => box.appendChild(createReminderRowElement(item)));
          wrapper.appendChild(groupEl);
        }
      });
    } else {
      // Apple Scheduled timeline view (Today, Tomorrow, Day by Day, Rest of Month, Future Months)
      renderWebScheduledTimeline(filtered, wrapper);
    }
  }

  function renderWebScheduledTimeline(items, wrapper) {
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const todayStr = today.toISOString().split('T')[0];

    const tomorrow = new Date(today);
    tomorrow.setDate(today.getDate() + 1);
    const tomorrowStr = tomorrow.toISOString().split('T')[0];

    const nextWeek = new Date(today);
    nextWeek.setDate(today.getDate() + 7);

    // Sort items chronologically
    const sorted = [...items].sort((a, b) => {
      const da = a.dueDate || '';
      const db = b.dueDate || '';
      if (da !== db) return da.localeCompare(db);
      const ta = a.dueTime || '';
      const tb = b.dueTime || '';
      return ta.localeCompare(tb);
    });

    const overdueItems = [];
    const todayItems = [];
    const tomorrowItems = [];
    const dayByDayItems = {};
    const restOfMonthItems = [];
    const futureMonthsItems = {};

    sorted.forEach(r => {
      const dStr = r.dueDate;
      if (!dStr) {
        todayItems.push(r);
        return;
      }
      const d = new Date(dStr + 'T00:00:00');
      if (d < today) {
        overdueItems.push(r);
      } else if (dStr === todayStr) {
        todayItems.push(r);
      } else if (dStr === tomorrowStr) {
        tomorrowItems.push(r);
      } else if (d < nextWeek) {
        if (!dayByDayItems[dStr]) dayByDayItems[dStr] = [];
        dayByDayItems[dStr].push(r);
      } else if (d.getFullYear() === today.getFullYear() && d.getMonth() === today.getMonth()) {
        restOfMonthItems.push(r);
      } else {
        const ymKey = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
        if (!futureMonthsItems[ymKey]) futureMonthsItems[ymKey] = { date: d, list: [] };
        futureMonthsItems[ymKey].list.push(r);
      }
    });

    // Helper to render date section box matching Apple Reminders
    const renderSection = (title, list, isOverdue = false) => {
      if (isOverdue && (!list || list.length === 0)) return;
      const count = list ? list.length : 0;
      const countBadge = count > 0 ? ` <span class="text-muted">(${count})</span>` : '';
      const groupEl = document.createElement('div');
      groupEl.className = 'rem-period-group';
      groupEl.innerHTML = `
        <div class="rem-period-heading" style="${isOverdue ? 'color:#ff453a;' : ''}">
          ${title}${countBadge}
        </div>
        <div class="rem-period-box"></div>
      `;
      const box = groupEl.querySelector('.rem-period-box');
      if (count === 0) {
        box.innerHTML = `
          <div style="padding:10px 16px;display:flex;align-items:center;">
            <span style="width:20px;height:20px;border-radius:50%;border:2px dashed var(--border-color);display:inline-block;opacity:0.6;"></span>
          </div>`;
      } else {
        list.forEach(item => box.appendChild(createReminderRowElement(item)));
      }
      wrapper.appendChild(groupEl);
    };

    if (overdueItems.length > 0) {
      renderSection('⚠️ Overdue', overdueItems, true);
    }
    renderSection('Today', todayItems);
    renderSection('Tomorrow', tomorrowItems);

    // Upcoming 5 individual days
    for (let i = 2; i <= 6; i++) {
      const d = new Date(today);
      d.setDate(today.getDate() + i);
      const dStr = d.toISOString().split('T')[0];
      const dayLabel = d.toLocaleDateString('en-US', { weekday: 'short', day: 'numeric', month: 'short' });
      renderSection(dayLabel, dayByDayItems[dStr] || []);
    }

    // Rest of Month
    const curMonthName = today.toLocaleDateString('en-US', { month: 'long' });
    renderSection(`Rest of ${curMonthName}`, restOfMonthItems);

    // Future 8 Months
    for (let m = 1; m <= 8; m++) {
      const d = new Date(today);
      d.setMonth(today.getMonth() + m);
      const ymKey = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
      const isCurYear = d.getFullYear() === today.getFullYear();
      const mLabel = isCurYear
        ? d.toLocaleDateString('en-US', { month: 'long' })
        : d.toLocaleDateString('en-US', { month: 'long', year: 'numeric' });
      const mList = futureMonthsItems[ymKey] ? futureMonthsItems[ymKey].list : [];
      renderSection(mLabel, mList);
    }
  }

  function createReminderRowElement(item) {
    const row = document.createElement('div');
    row.className = `rem-item-row ${item.completed ? 'is-completed' : ''}`;

    let prioBadge = '';
    if (item.priority === 'HIGH') prioBadge = '<span class="rem-priority-badge">!!!</span>';
    else if (item.priority === 'MEDIUM') prioBadge = '<span class="rem-priority-badge">!!</span>';
    else if (item.priority === 'LOW') prioBadge = '<span class="rem-priority-badge">!</span>';

    const flagBadge = item.flagged ? '<span>🚩</span>' : '';
    const subjectPill = item.subject ? `<span class="rem-subject-pill">${escapeHtml(item.subject)}</span>` : '';

    const todayStr = new Date().toISOString().split('T')[0];
    let dueStr = item.dueDate || '';
    if (dueStr === todayStr) dueStr = 'Today';

    let timeStr = item.dueTime ? `at ${item.dueTime}` : '';
    const timeDisplay = dueStr ? `<span>📅 ${dueStr} ${timeStr}</span>` : '';

    row.innerHTML = `
      <button class="rem-circle-check ${item.completed ? 'completed' : ''}" title="Toggle complete">
        ${item.completed ? '✓' : ''}
      </button>
      <div class="rem-item-content">
        <div class="rem-item-title-row">
          <span class="rem-item-title">${escapeHtml(item.title)}</span>
          ${prioBadge}
          ${flagBadge}
        </div>
        <div class="rem-item-meta">
          ${subjectPill}
          ${timeDisplay}
        </div>
        ${item.notes ? `<div class="rem-item-notes">📝 ${escapeHtml(item.notes)}</div>` : ''}
      </div>
      <div class="rem-actions-bar">
        <button class="rem-icon-btn btn-flag" title="Flag">${item.flagged ? '🚩' : '🏳️'}</button>
        <button class="rem-icon-btn btn-edit" title="Edit">✏️</button>
        <button class="rem-icon-btn btn-del" title="Delete">🗑️</button>
      </div>
    `;

    // Event Listeners
    row.querySelector('.rem-circle-check').addEventListener('click', () => toggleReminderCompleted(item));
    row.querySelector('.btn-flag').addEventListener('click', () => toggleReminderFlag(item));
    row.querySelector('.btn-edit').addEventListener('click', () => openReminderModal(item));
    row.querySelector('.btn-del').addEventListener('click', () => deleteReminder(item));

    return row;
  }

  async function toggleReminderCompleted(item) {
    try {
      const res = await fetch('/api/reminders', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ id: item.id, completed: String(!item.completed) })
      });
      if (res.ok) {
        item.completed = !item.completed;
        updateReminderBadges();
        renderRemindersList();
      }
    } catch (e) {
      console.error(e);
    }
  }

  async function toggleReminderFlag(item) {
    try {
      const res = await fetch('/api/reminders', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ id: item.id, flagged: String(!item.flagged) })
      });
      if (res.ok) {
        item.flagged = !item.flagged;
        updateReminderBadges();
        renderRemindersList();
      }
    } catch (e) {
      console.error(e);
    }
  }

  async function deleteReminder(item) {
    if (!confirm(`Delete reminder "${item.title}"?`)) return;
    try {
      const res = await fetch(`/api/reminders?id=${encodeURIComponent(item.id)}`, {
        method: 'DELETE'
      });
      if (res.ok) {
        remindersData = remindersData.filter(r => r.id !== item.id);
        updateReminderBadges();
        renderRemindersList();
      }
    } catch (e) {
      console.error(e);
    }
  }

  function openReminderModal(existing) {
    editingReminderId = existing ? existing.id : null;
    const modal = document.getElementById('reminderModal');
    const modalTitle = document.getElementById('reminderModalTitle');
    const titleInp = document.getElementById('remModalTitleInput');
    const notesInp = document.getElementById('remModalNotesInput');
    const subjectSel = document.getElementById('remModalSubjectSelect');
    const dateInp = document.getElementById('remModalDateInput');
    const timeInp = document.getElementById('remModalTimeInput');
    const prioSel = document.getElementById('remModalPrioritySelect');
    const flagInp = document.getElementById('remModalFlaggedInput');

    // Populate Subjects
    subjectSel.innerHTML = '';
    const defOption = document.createElement('option');
    defOption.value = 'General';
    defOption.textContent = 'General';
    subjectSel.appendChild(defOption);
    subjectsData.forEach(sub => {
      if (sub !== 'General') {
        const opt = document.createElement('option');
        opt.value = sub;
        opt.textContent = sub;
        subjectSel.appendChild(opt);
      }
    });

    const todayStr = new Date().toISOString().split('T')[0];

    if (existing) {
      modalTitle.textContent = 'Edit Reminder';
      titleInp.value = existing.title || '';
      notesInp.value = existing.notes || '';
      subjectSel.value = existing.subject || 'General';
      dateInp.value = existing.dueDate || todayStr;
      timeInp.value = existing.dueTime || '09:00';
      prioSel.value = existing.priority || 'NONE';
      flagInp.checked = Boolean(existing.flagged);
    } else {
      modalTitle.textContent = 'New Reminder';
      titleInp.value = '';
      notesInp.value = '';
      subjectSel.value = 'General';
      dateInp.value = todayStr;
      timeInp.value = '09:00';
      prioSel.value = 'NONE';
      flagInp.checked = false;
    }

    modal.classList.remove('hidden');
    titleInp.focus();
  }

  function derivePeriodFromTime(timeStr) {
    if (!timeStr) return 'ALL_DAY';
    const clean = timeStr.trim().toLowerCase();
    let hour = 9;
    const match = clean.match(/^(\d{1,2}):(\d{2})\s*(am|pm)?$/);
    if (match) {
      hour = parseInt(match[1], 10);
      const isPm = match[3] === 'pm';
      const isAm = match[3] === 'am';
      if (isPm && hour < 12) hour += 12;
      if (isAm && hour === 12) hour = 0;
    } else {
      const parts = clean.split(':');
      if (parts.length > 0) hour = parseInt(parts[0], 10) || 9;
    }
    if (hour >= 5 && hour < 12) return 'MORNING';
    if (hour >= 12 && hour < 17) return 'AFTERNOON';
    if (hour >= 17 && hour < 21) return 'EVENING';
    return 'NIGHT';
  }

  async function saveReminderFromModal() {
    const titleInp = document.getElementById('remModalTitleInput');
    const notesInp = document.getElementById('remModalNotesInput');
    const subjectSel = document.getElementById('remModalSubjectSelect');
    const dateInp = document.getElementById('remModalDateInput');
    const timeInp = document.getElementById('remModalTimeInput');
    const prioSel = document.getElementById('remModalPrioritySelect');
    const flagInp = document.getElementById('remModalFlaggedInput');

    const title = titleInp.value.trim();
    if (!title) {
      alert('Please enter a reminder title');
      return;
    }

    const timeVal = timeInp.value || '09:00';
    const payload = {
      title,
      notes: notesInp.value.trim(),
      subject: subjectSel.value,
      dueDate: dateInp.value,
      dueTime: timeVal,
      period: derivePeriodFromTime(timeVal),
      priority: prioSel.value,
      flagged: String(flagInp.checked)
    };

    try {
      if (editingReminderId) {
        payload.id = editingReminderId;
        const res = await fetch('/api/reminders', {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload)
        });
        if (res.ok) {
          await loadReminders();
          document.getElementById('reminderModal').classList.add('hidden');
        }
      } else {
        const res = await fetch('/api/reminders', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload)
        });
        if (res.ok) {
          await loadReminders();
          document.getElementById('reminderModal').classList.add('hidden');
        }
      }
    } catch (e) {
      console.error(e);
      alert('Error saving reminder');
    }
  }

  function applyStudyDaySettingsFromServer(settData) {
    if (!settData) return;
    studyDayPrefs = {
      studyDayMode: settData.studyDayMode || 'CALENDAR',
      bedtime: settData.bedtime || '03:00',
      wakeTime: settData.wakeTime || '11:00',
      recommendedBoundary: settData.recommendedBoundary || '07:00',
      customBoundary: settData.customBoundary || '07:00',
      effectiveBoundary: settData.effectiveBoundary || '00:00',
      effectiveBoundaryMinutes: settData.effectiveBoundaryMinutes != null
        ? Number(settData.effectiveBoundaryMinutes)
        : sdTimeToMinutes(settData.effectiveBoundary || '00:00'),
      onboardingCompleted: Boolean(settData.onboardingCompleted)
    };
  }

  function initStudyDayPreferencesUI() {
    const modeRadios = document.querySelectorAll('input[name="sdMode"]');
    const adaptiveFields = document.getElementById('sdAdaptiveFields');
    const customFields = document.getElementById('sdCustomFields');
    const bedtimeInp = document.getElementById('sdBedtime');
    const wakeInp = document.getElementById('sdWakeTime');
    const customInp = document.getElementById('sdCustomBoundary');
    const recEl = document.getElementById('sdRecommendedBoundary');
    const windowTextEl = document.getElementById('sdReportingWindowText');
    const sleepSegEl = document.getElementById('sdSleepSegment');
    const markerEl = document.getElementById('sdBoundaryMarker');
    const noteEl = document.getElementById('sdMidnightNote');
    const errEl = document.getElementById('sdValidationMsg');
    const btnSave = document.getElementById('btnSdSave');
    const btnCancel = document.getElementById('btnSdCancel');
    const btnReset = document.getElementById('btnSdReset');

    if (!modeRadios.length) return;

    function syncInputsFromSaved() {
      modeRadios.forEach(r => { r.checked = (r.value === studyDayPrefs.studyDayMode); });
      if (bedtimeInp) bedtimeInp.value = studyDayPrefs.bedtime || '03:00';
      if (wakeInp) wakeInp.value = studyDayPrefs.wakeTime || '11:00';
      if (customInp) customInp.value = studyDayPrefs.customBoundary || '07:00';
      updatePreview();
    }

    function getSelectedMode() {
      for (const r of modeRadios) {
        if (r.checked) return r.value;
      }
      return 'CALENDAR';
    }

    function updatePreview() {
      const mode = getSelectedMode();
      if (adaptiveFields) adaptiveFields.classList.toggle('hidden', mode !== 'ADAPTIVE');
      if (customFields) customFields.classList.toggle('hidden', mode !== 'CUSTOM');

      const bed = bedtimeInp ? bedtimeInp.value : '03:00';
      const wake = wakeInp ? wakeInp.value : '11:00';
      const customB = customInp ? customInp.value : '07:00';

      let eff = '00:00';
      let errorMsg = '';

      if (mode === 'ADAPTIVE') {
        const rec = sdRecommendBoundary(bed, wake);
        if (!rec) {
          errorMsg = 'Bedtime and wake-up time cannot be identical in Adaptive mode.';
          if (recEl) recEl.textContent = 'Invalid';
          eff = studyDayPrefs.effectiveBoundary || '00:00';
        } else {
          if (recEl) recEl.textContent = sdFormatAmPm(rec);
          eff = rec;
        }
      } else if (mode === 'CUSTOM') {
        eff = customB || '00:00';
      } else {
        eff = '00:00';
      }

      if (errEl) {
        errEl.textContent = errorMsg;
        errEl.classList.toggle('hidden', !errorMsg);
      }

      const ampm = sdFormatAmPm(eff);
      if (windowTextEl) windowTextEl.textContent = `${ampm} – ${ampm} (next day)`;
      if (noteEl) {
        noteEl.textContent = eff === '00:00'
          ? 'Midnight-to-midnight reporting.'
          : `Sessions before ${ampm} belong to the previous study day.`;
      }

      const effMin = sdTimeToMinutes(eff);
      if (markerEl) markerEl.style.left = `${(effMin / 1440) * 100}%`;

      if (sleepSegEl) {
        if (mode === 'ADAPTIVE') {
          sleepSegEl.classList.remove('hidden');
          const bMin = sdTimeToMinutes(bed);
          const wMin = sdTimeToMinutes(wake);
          const dur = (wMin - bMin + 1440) % 1440;
          const leftPct = (bMin / 1440) * 100;
          const widthPct = Math.min(100 - leftPct, (dur / 1440) * 100);
          sleepSegEl.style.left = `${leftPct}%`;
          sleepSegEl.style.width = `${widthPct}%`;
        } else {
          sleepSegEl.classList.add('hidden');
        }
      }
    }

    modeRadios.forEach(r => r.addEventListener('change', updatePreview));
    if (bedtimeInp) bedtimeInp.addEventListener('input', updatePreview);
    if (wakeInp) wakeInp.addEventListener('input', updatePreview);
    if (customInp) customInp.addEventListener('input', updatePreview);

    if (btnCancel) {
      btnCancel.addEventListener('click', () => syncInputsFromSaved());
    }

    if (btnReset) {
      btnReset.addEventListener('click', async () => {
        modeRadios.forEach(r => { r.checked = (r.value === 'CALENDAR'); });
        updatePreview();
        await saveStudyDayPrefs({ studyDayMode: 'CALENDAR', onboardingCompleted: true });
      });
    }

    if (btnSave) {
      btnSave.addEventListener('click', async () => {
        const mode = getSelectedMode();
        const bed = bedtimeInp ? bedtimeInp.value : '03:00';
        const wake = wakeInp ? wakeInp.value : '11:00';
        const customB = customInp ? customInp.value : '07:00';
        if (mode === 'ADAPTIVE' && bed === wake) {
          if (errEl) {
            errEl.textContent = 'Bedtime and wake-up time cannot be identical in Adaptive mode.';
            errEl.classList.remove('hidden');
          }
          return;
        }
        await saveStudyDayPrefs({
          studyDayMode: mode,
          bedtime: bed,
          wakeTime: wake,
          customBoundary: customB,
          onboardingCompleted: true
        });
      });
    }

    async function saveStudyDayPrefs(payload) {
      try {
        const res = await fetch('/api/settings', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload)
        });
        const data = await res.json();
        if (!res.ok) {
          if (errEl) {
            errEl.textContent = data.error || 'Failed to save Study Day preferences.';
            errEl.classList.remove('hidden');
          }
          return;
        }
        applyStudyDaySettingsFromServer(data);
        syncInputsFromSaved();
        renderLogs();
        updateGoalWidget();
        renderAnalysis();
        if (typeof loadInsights === 'function') loadInsights();
        lastObservedStudyDate = getCurrentStudyDateStr();
      } catch (e) {
        if (errEl) {
          errEl.textContent = 'Network error saving Study Day preferences.';
          errEl.classList.remove('hidden');
        }
      }
    }

    syncInputsFromSaved();
  }

  function maybeShowStudyDayOnboarding(settData) {
    if (!settData || settData.onboardingCompleted) return;
    const modal = document.getElementById('studyDayOnboardingModal');
    if (!modal) return;
    const bedInp = document.getElementById('onboardBedtime');
    const wakeInp = document.getElementById('onboardWakeTime');
    const recEl = document.getElementById('onboardRecommendedBoundary');
    const errEl = document.getElementById('onboardValidationMsg');

    function updateRec() {
      const rec = sdRecommendBoundary(bedInp.value, wakeInp.value);
      if (!rec) {
        recEl.textContent = 'Invalid (bedtime = wake-up)';
      } else {
        recEl.textContent = sdFormatAmPm(rec);
        errEl.classList.add('hidden');
      }
    }
    bedInp.addEventListener('input', updateRec);
    wakeInp.addEventListener('input', updateRec);
    updateRec();

    async function finishOnboarding(payload) {
      const res = await fetch('/api/settings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      const data = await res.json();
      if (!res.ok) {
        errEl.textContent = data.error || 'Invalid input.';
        errEl.classList.remove('hidden');
        return;
      }
      applyStudyDaySettingsFromServer(data);
      modal.classList.add('hidden');
      initStudyDayPreferencesUI();
      renderLogs();
      updateGoalWidget();
      renderAnalysis();
    }

    document.getElementById('btnOnboardConfigure').addEventListener('click', () => {
      if (bedInp.value === wakeInp.value) {
        errEl.textContent = 'Bedtime and wake-up time cannot be identical.';
        errEl.classList.remove('hidden');
        return;
      }
      finishOnboarding({
        studyDayMode: 'ADAPTIVE',
        bedtime: bedInp.value,
        wakeTime: wakeInp.value,
        onboardingCompleted: true
      });
    });

    document.getElementById('btnOnboardCalendar').addEventListener('click', () => {
      finishOnboarding({ studyDayMode: 'CALENDAR', onboardingCompleted: true });
    });

    document.getElementById('btnOnboardSkip').addEventListener('click', () => {
      finishOnboarding({ onboardingCompleted: true });
    });

    modal.classList.remove('hidden');
  }

})();

