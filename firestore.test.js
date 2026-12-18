const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user cannot read or write conversations, messages, or memories", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Hack",
        personaId: "general",
        lastMessagePreview: "Hi",
        pinned: false,
        createdAt: past,
        updatedAt: past,
      })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_1")
      .set({
        userId: ALICE_UID,
        category: "Preference",
        fact: "Likes Kotlin",
        createdAt: past,
      })
  );
});

test("Owner can create, update, pin, list, and delete conversations and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1");

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Kotlin Study Plan",
      personaId: "coder",
      lastMessagePreview: "Plan my week",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );

  // Partial metadata update preserving createdAt
  await assertSucceeds(
    convRef.update({
      title: "Kotlin & Compose Study Plan",
      personaId: "coder",
      lastMessagePreview: "Updated plan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Pin toggle partial update
  await assertSucceeds(
    convRef.update({
      pinned: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Message create without optional imageUri
  const msg1Ref = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msg1Ref.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      content: "Plan my week",
      personaId: "coder",
      hasImage: false,
      createdAt: new Date(Date.now() - 800),
    })
  );

  // Message create with optional imageUri
  const msg2Ref = convRef.collection("messages").doc("msg_2");
  await assertSucceeds(
    msg2Ref.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      content: "Analyze this screenshot",
      personaId: "coder",
      hasImage: true,
      imageUri: "content://media/picker/0/1234",
      createdAt: new Date(Date.now() - 600),
    })
  );

  await assertSucceeds(convRef.collection("messages").get());
  await assertSucceeds(msg2Ref.delete());
  await assertSucceeds(convRef.delete());
});

test("Owner can create, list, and delete personal memories", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memories")
    .doc("mem_1");

  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      category: "Identity",
      fact: "I am an Android developer from Dhaka.",
      createdAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertSucceeds(memRef.delete());
});

test("Cross-user access is strictly denied", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .set({
        userId: BOB_UID,
        title: "Bob Private",
        personaId: "general",
        lastMessagePreview: "Secret",
        pinned: false,
        createdAt: created,
        updatedAt: created,
      });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("memories")
      .doc("bob_mem")
      .set({
        userId: BOB_UID,
        category: "Goal",
        fact: "Bob private goal",
        createdAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("conversations").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .update({ pinned: true })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("memories")
      .doc("bob_mem")
      .delete()
  );
});

test("Schema guards reject ghost fields, @DocumentId id keys, immutable createdAt changes, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);

  // Reject @DocumentId 'id' field in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_bad_id")
      .set({
        id: "conv_bad_id",
        userId: ALICE_UID,
        title: "Bad Payload",
        personaId: "general",
        lastMessagePreview: "Hi",
        pinned: false,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_future")
      .set({
        userId: ALICE_UID,
        category: "Preference",
        fact: "Future timestamp",
        createdAt: future,
      })
  );

  // Reject ghost field & createdAt mutation on update
  const validConv = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_valid");
  await assertSucceeds(
    validConv.set({
      userId: ALICE_UID,
      title: "Valid",
      personaId: "general",
      lastMessagePreview: "Hello",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    validConv.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    validConv.update({
      pinned: true,
      isAdmin: true,
    })
  );
});
