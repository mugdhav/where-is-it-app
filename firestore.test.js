const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validItemPayload(userId, created, overrides = {}) {
  return {
    userId,
    title: "Pickle Jar",
    canonicalName: "Pickle Jar",
    displayName: "अचार की बरनी",
    multilingualAliases: [
      "pickle jar",
      "jar of pickle",
      "achar ki barni",
      "अचार की बरनी",
      "lonchyachi barni",
      "लोणच्याची बरणी"
    ],
    visualSignature: "Clear glass jar with red lid containing mango pickle",
    detectedLanguage: "hi",
    locationSummary: "Top kitchen shelf",
    locationDescription: "Top kitchen shelf",
    transcript: "अचार की बरनी रसोई की ऊपर वाली अलमारी में रखी है",
    photoPath: "/data/user/0/app/files/photos/item_1.jpg",
    archived: false,
    createdAt: created,
    updatedAt: created,
    ...overrides,
  };
}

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

test("Unauthenticated user cannot list, read, write, or delete items", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/items`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/items/item_1`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/items/item_1`).set(validItemPayload(ALICE_UID, created))
  );
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/items/item_1`).delete());
});

test("Authenticated owner can create (with and without optional media/URLs), list, relocate/archive update, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create without optional audioPath/audioUrl/photoUrl
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").set(
      validItemPayload(ALICE_UID, created)
    )
  );

  // Create with optional audioPath and Cloud Storage URLs
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_2").set(
      validItemPayload(ALICE_UID, created, {
        title: "Reading Glasses",
        canonicalName: "Reading Glasses",
        displayName: "चश्मा",
        multilingualAliases: ["glasses", "reading glasses", "chashma", "चश्मा", "चष्मा"],
        visualSignature: "Black-framed reading glasses in brown case",
        detectedLanguage: "mixed",
        locationSummary: "Bedside drawer",
        locationDescription: "Bedside drawer",
        transcript: "मेरा चश्मा bedside drawer में है",
        photoPath: "/data/user/0/app/files/photos/item_2.jpg",
        photoUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/photo_2.jpg",
        audioPath: "/data/user/0/app/files/audio/voice_2.m4a",
        audioUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/voice_2.m4a",
      })
    )
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").orderBy("createdAt", "desc").get()
  );

  // Partial update: archive action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").update({
      archived: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update: duplicate relocation / details update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_2").update({
      title: "Spectacles",
      canonicalName: "Spectacles",
      displayName: "चश्मा",
      multilingualAliases: ["glasses", "spectacles", "chashma", "चश्मा", "चष्मा"],
      visualSignature: "Black-framed spectacles",
      detectedLanguage: "mr",
      locationSummary: "Top bedside drawer",
      locationDescription: "Top bedside drawer",
      transcript: "चष्मा वरच्या ड्रॉवरमध्ये आहे",
      photoPath: "/data/user/0/app/files/photos/item_2_new.jpg",
      audioPath: "/data/user/0/app/files/audio/voice_2_new.m4a",
      archived: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update: Cloud Storage URL backfill
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").update({
      photoUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/photo_1.jpg",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").delete()
  );
});

test("Cross-user access is denied for read, list, update, and delete", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(`users/${BOB_UID}/items/bob_item`).set(
      validItemPayload(BOB_UID, created, { title: "Wallet", canonicalName: "Wallet" })
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/items`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/items/bob_item`).get());
  await assertFails(
    aliceDb.doc(`users/${BOB_UID}/items/bob_item`).update({
      archived: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.doc(`users/${BOB_UID}/items/bob_item`).delete());
});

test("Rejects @DocumentId id key, ghost fields, invalid detectedLanguage, immutable createdAt mutation, future timestamps, and oversized strings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Rejects extra `id` field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_bad_id`).set(
      validItemPayload(ALICE_UID, created, { id: "item_bad_id" })
    )
  );

  // Rejects ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_ghost`).set(
      validItemPayload(ALICE_UID, created, { isAdmin: true })
    )
  );

  // Rejects invalid detectedLanguage enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_bad_lang`).set(
      validItemPayload(ALICE_UID, created, { detectedLanguage: "fr" })
    )
  );

  // Rejects future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_future`).set(
      validItemPayload(ALICE_UID, created, { createdAt: new Date(Date.now() + 60000) })
    )
  );

  // Rejects oversized title (>120 chars)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_big`).set(
      validItemPayload(ALICE_UID, created, { title: "A".repeat(121) })
    )
  );

  // Setup valid doc to test immutable update rejections
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/items/item_valid`).set(
      validItemPayload(ALICE_UID, created)
    )
  );

  // Rejects createdAt mutation on update
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_valid`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rejects userId spoofing on update
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/items/item_valid`).update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
