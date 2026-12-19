const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";
const FOUNDER_UID = "founder_omar_1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

const validProfile = (uid, overrides = {}) => ({
  userId: uid,
  displayName: "أحمد علي",
  email: "ahmed@example.com",
  stage: "secondary",
  grade: 4,
  governorate: "القاهرة",
  voicePreference: "male",
  speechRate: 1.0,
  darkModePref: "system",
  soundEffectsEnabled: true,
  notificationsEnabled: true,
  minorFlag: true,
  guardianConsent: true,
  termsAccepted: true,
  role: "student",
  planId: "free",
  messagesUsed: 0,
  voiceSecondsUsed: 0,
  filesUploadedCount: 0,
  storiesGeneratedCount: 0,
  accountSuspended: false,
  createdAt: new Date(Date.now() - 2000),
  updatedAt: new Date(Date.now() - 1000),
  ...overrides,
});

test("Unauthenticated users cannot read or write user profiles or conversations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertFails(unauthDb.collection("curriculum_sources").get());
  await assertFails(unauthDb.collection("plans").get());
});

test("Student can create own profile but cannot self-assign admin role or paid plan", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));

  // Reject role escalation
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set(validProfile(BOB_UID, { role: "founder" }))
  );
  // Reject setting own profile to admin on fresh doc
  const charlieDb = testEnv.authenticatedContext("charlie_3").firestore();
  await assertFails(
    charlieDb.collection("users").doc("charlie_3").set(validProfile("charlie_3", { role: "admin" }))
  );
  // Reject setting own profile to paid plan
  await assertFails(
    charlieDb.collection("users").doc("charlie_3").set(validProfile("charlie_3", { planId: "yearly" }))
  );
  // Reject partial update escalating role or plan
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({ role: "founder", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({ planId: "monthly", updatedAt: new Date(Date.now() - 500) })
  );
  // Allow valid student profile update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "أحمد محمد",
      grade: 5,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks reading or modifying another student's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfile(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("conversations").doc("conv_1").set({
      userId: BOB_UID,
      title: "شرح الفيزياء",
      subject: "الفيزياء",
      grade: 4,
      lastMessagePreview: "قانون نيوتن الأول",
      messageCount: 1,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 1000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("conversations").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("conversations").doc("conv_1").delete()
  );
});

test("Owner can manage own conversations, messages, study tasks, quizzes, and stories", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "درس الجبر",
      subject: "الرياضيات",
      grade: 4,
      lastMessagePreview: "حل المعادلة",
      messageCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        senderRole: "user",
        content: "اشرحلي المعادلة التربيعية",
        createdAt: now,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_bad_time")
      .set({
        userId: ALICE_UID,
        senderRole: "user",
        content: "test",
        createdAt: new Date(Date.now() + 120000),
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyTasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "مراجعة الوحدة الأولى",
      subject: "العلوم",
      dueDateLabel: "اليوم",
      priority: "high",
      completed: false,
      notes: "حل 5 مسائل",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quizAttempts").doc("quiz_1").set({
      userId: ALICE_UID,
      subject: "الرياضيات",
      lessonTitle: "المعادلات التربيعية",
      difficulty: "medium",
      totalQuestions: 5,
      correctAnswers: 4,
      percentage: 80,
      weakTopics: "القانون العام",
      strongTopics: "التحليل",
      createdAt: now,
    })
  );
});

test("Email spoofing cannot bypass admin rules; verified founder can manage curriculum and plans", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_user", {
      email: "omar.0.mo1amed@gmail.com",
      email_verified: false,
    })
    .firestore();

  const founderDb = testEnv
    .authenticatedContext(FOUNDER_UID, {
      email: "omar.0.mo1amed@gmail.com",
      email_verified: true,
    })
    .firestore();

  const now = new Date(Date.now() - 1000);
  const planPayload = {
    titleAr: "الخطة الشهرية",
    priceEgp: 99,
    billingCycle: "monthly",
    messageLimit: 500,
    voiceMinutesLimit: 120,
    filesLimit: 40,
    storiesLimit: 30,
    features: "شرح كامل واختبارات غير محدودة",
    active: true,
    updatedAt: now,
  };

  await assertFails(spoofDb.collection("plans").doc("monthly").set(planPayload));
  await assertSucceeds(founderDb.collection("plans").doc("monthly").set(planPayload));
});

test("Student can read curriculum & plans and submit reports, but cannot modify admin collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(aliceDb.collection("curriculum_sources").get());
  await assertSucceeds(aliceDb.collection("plans").get());
  await assertFails(aliceDb.collection("audit_logs").get());
  await assertFails(
    aliceDb.collection("curriculum_sources").doc("src_1").set({
      stage: "prep",
      grade: 1,
      subject: "العلوم",
      unitTitle: "الوحدة الأولى",
      lessonTitle: "المادة وخواصها",
      academicYear: "2026-2027",
      referenceName: "ملخص الوزارة",
      contentSummary: "شرح خواص المادة الفيزيائية والكيميائية.",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Report creation allowed with status == open
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      messageExcerpt: "إجابة تحتاج مراجعة",
      reason: "معلومة غير دقيقة",
      status: "open",
      createdAt: now,
    })
  );

  // Query own reports allowed; unfiltered query rejected
  await assertSucceeds(
    aliceDb.collection("reports").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("reports").get());
});
