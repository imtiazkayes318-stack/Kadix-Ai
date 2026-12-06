const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_kadix_123";
const BOB_UID = "bob_kadix_456";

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write user profiles, chats, messages, or memories", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("chats").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      preferredLanguage: "auto",
      responseStyle: "balanced",
      memoryConsentEnabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated owner can create and update their own UserProfile, while cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Kadix",
      email: "alice@kadixdigital.com",
      preferredLanguage: "auto",
      responseStyle: "balanced",
      memoryConsentEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update matching Kotlin updateCloudPreferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "bn",
      responseStyle: "concise",
      memoryConsentEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / role escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can batch-create chat + messages, rename, pin, and list; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const chatRef = aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_1");
  const userMsgRef = chatRef.collection("messages").doc("msg_1");
  const modelMsgRef = chatRef.collection("messages").doc("msg_2");

  const batch = aliceDb.batch();
  batch.set(chatRef, {
    userId: ALICE_UID,
    title: "Kotlin Coroutines Help",
    lastMessagePreview: "Explain structured concurrency",
    messageCount: 2,
    pinned: false,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(userMsgRef, {
    userId: ALICE_UID,
    chatId: "chat_1",
    role: "user",
    text: "Explain structured concurrency",
    hasImageAttachment: false,
    sequenceNumber: 0,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(modelMsgRef, {
    userId: ALICE_UID,
    chatId: "chat_1",
    role: "model",
    text: "",
    hasImageAttachment: false,
    sequenceNumber: 1,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Finalize model message + update chat preview
  const batch2 = aliceDb.batch();
  batch2.update(modelMsgRef, {
    text: "Structured concurrency scopes coroutines to a lifecycle.",
    updatedAt: new Date(Date.now() - 1000),
  });
  batch2.update(chatRef, {
    lastMessagePreview: "Structured concurrency scopes coroutines to a lifecycle.",
    messageCount: 2,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(batch2.commit());

  // Rename & Pin
  await assertSucceeds(
    chatRef.update({ title: "Coroutines Guide", updatedAt: new Date(Date.now() - 500) })
  );
  await assertSucceeds(
    chatRef.update({ pinned: true, updatedAt: new Date(Date.now() - 400) })
  );

  // List chats & messages
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").orderBy("updatedAt", "desc").get()
  );
  await assertSucceeds(
    chatRef.collection("messages").orderBy("sequenceNumber", "asc").get()
  );

  // Reject @DocumentId "id" key inside payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_bad").set({
      id: "chat_bad",
      userId: ALICE_UID,
      title: "Bad Chat",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chats").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_1").delete());
});

test("Authenticated owner can CRUD personal AI memories; cross-user and future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 4000);

  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      title: "Preferred Stack",
      content: "Builds Android apps using Kotlin and Jetpack Compose.",
      category: "project",
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    memRef.update({
      title: "Preferred Stack",
      content: "Builds Android apps using Kotlin, Compose, and Firebase.",
      category: "project",
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").orderBy("updatedAt", "desc").get()
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_future").set({
      userId: ALICE_UID,
      title: "Tampered Time",
      content: "Future timestamp test",
      category: "general",
      enabled: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").delete());
});
