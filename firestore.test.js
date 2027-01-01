const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_user_123";
const BOB = "bob_user_456";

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

function nowPast(offsetMs = 1000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated users cannot read or write any ShinaAI data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE).get());
  await assertFails(db.collection("users").doc(ALICE).collection("memories").get());
  await assertFails(
    db.collection("users").doc(ALICE).collection("memories").doc("m1").set({
      userId: ALICE,
      category: "FACT",
      keyTitle: "Name",
      content: "Alice",
      pinned: false,
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("User profile enforces strict owner isolation, schema bounds, and rejects ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const created = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      displayName: "سارا",
      email: "sara@example.com",
      preferredModel: "AUTO",
      memoryEnabled: true,
      voiceSpeed: 1.0,
      voicePitch: 1.0,
      darkMode: "DARK",
      wakeWordEnabled: false,
      totalMessages: 0,
      totalTokensEstimate: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE).update({ displayName: "Hacked", updatedAt: nowPast() })
  );

  // Owner partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      preferredModel: "GEMINI_4_HYDROGEN",
      voiceSpeed: 1.25,
      updatedAt: nowPast(),
    })
  );

  // Ghost field & invalid range denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      voiceSpeed: 5.0,
      updatedAt: nowPast(),
    })
  );
  // List on /users denied
  await assertFails(aliceDb.collection("users").get());
  // Future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Conversations and messages follow Kotlin-aligned payloads and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = nowPast(4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("conversations").doc("conv_1").set({
      userId: ALICE,
      title: "گفتگوی جدید",
      modelUsed: "gemini-4-hydrogen",
      messageCount: 1,
      lastMessagePreview: "سلام شینا",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      userId: ALICE,
      role: "USER",
      content: "سلام شینا",
      modelId: "gemini-4-hydrogen",
      tokensEstimate: 4,
      voiceInput: true,
      createdAt: ts,
    })
  );

  // Messages are immutable
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("conversations").doc("conv_1").collection("messages").doc("msg_1").update({
      content: "Edited",
    })
  );

  // Extra @DocumentId 'id' field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("conversations").doc("conv_2").set({
      id: "conv_2",
      userId: ALICE,
      title: "Bad",
      modelUsed: "gemini-4-hydrogen",
      messageCount: 0,
      lastMessagePreview: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user list denied
  await assertFails(bobDb.collection("users").doc(ALICE).collection("conversations").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("conversations").get());
});

test("Memories CRUD works for owner and rejects cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = nowPast(3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("memories").doc("mem_1").set({
      userId: ALICE,
      category: "PROJECT",
      keyTitle: "پروژه اصلی",
      content: "ساخت دستیار هوشمند ShinaAI",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("memories").doc("mem_1").update({
      content: "نسخه اندروید و بک‌اند ShinaAI",
      pinned: false,
      updatedAt: nowPast(),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE).collection("memories").doc("mem_1").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("memories").doc("mem_1").delete());
});

test("AgentTasks enforce terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const ts = nowPast(3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("agentTasks").doc("task_1").set({
      userId: ALICE,
      goal: "طراحی وب‌سایت معرفی",
      status: "AWAITING_APPROVAL",
      summary: "برنامه آماده تأیید",
      steps: [
        {
          title: "طراحی ساختار صفحات",
          tool: "WEB_ARCHITECT",
          status: "PENDING",
          requiresApproval: false,
          output: "",
        },
      ],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("agentTasks").doc("task_1").update({
      status: "COMPLETED",
      summary: "تمام مراحل انجام شد",
      updatedAt: nowPast(),
    })
  );

  // Terminal state cannot be mutated again
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("agentTasks").doc("task_1").update({
      status: "RUNNING",
      updatedAt: nowPast(),
    })
  );
});

test("CodeProjects and UsageLogs enforce validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const ts = nowPast(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("codeProjects").doc("proj_1").set({
      userId: ALICE,
      name: "نمونه کاتلین",
      language: "KOTLIN",
      description: "تست کامپوز",
      fileName: "Main.kt",
      codeContent: "fun main() = println(\"Salam\")",
      explanation: "کد ساده کاتلین",
      version: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("usageLogs").doc("log_1").set({
      userId: ALICE,
      modelId: "gemini-4-hydrogen",
      feature: "CHAT",
      inputTokens: 120,
      outputTokens: 340,
      latencyMs: 1450,
      succeeded: true,
      createdAt: ts,
    })
  );

  // UsageLogs cannot be tampered with via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("usageLogs").doc("log_1").update({
      outputTokens: 0,
    })
  );
});
