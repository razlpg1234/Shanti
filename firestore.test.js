const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HUSBAND_UID = "husband_uid_1";
const WIFE_UID = "wife_uid_2";
const OTHER_UID = "other_uid_3";
const HUSBAND_EMAIL_HASH = "a".repeat(64);
const WIFE_EMAIL_HASH = "b".repeat(64);

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 1000) {
  return new Date(Date.now() - ms);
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

async function seedProfiles() {
  const past = nowMinus(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(HUSBAND_UID).set({
      userId: HUSBAND_UID,
      fullName: "Arif Rahman",
      firstName: "Arif",
      username: "arif_bd",
      email: "arif@gmail.com",
      role: "husband",
      pairingStatus: "unpaired",
      language: "bn",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("users").doc(WIFE_UID).set({
      userId: WIFE_UID,
      fullName: "Nadia Islam",
      firstName: "Nadia",
      username: "nadia_bd",
      email: "nadia@gmail.com",
      role: "wife",
      pairingStatus: "unpaired",
      language: "bn",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("usernames").doc("arif_bd").set({
      uid: HUSBAND_UID,
      firstName: "Arif",
      username: "arif_bd",
      role: "husband",
      paired: false,
    });
    await db.collection("usernames").doc("nadia_bd").set({
      uid: WIFE_UID,
      firstName: "Nadia",
      username: "nadia_bd",
      role: "wife",
      paired: false,
    });
    await db.collection("emailLookups").doc(HUSBAND_EMAIL_HASH).set({
      uid: HUSBAND_UID,
      firstName: "Arif",
      username: "arif_bd",
      role: "husband",
      paired: false,
    });
    await db.collection("emailLookups").doc(WIFE_EMAIL_HASH).set({
      uid: WIFE_UID,
      firstName: "Nadia",
      username: "nadia_bd",
      role: "wife",
      paired: false,
    });
  });
}

test("Users cannot list all users, usernames, or emailLookups", async () => {
  await seedProfiles();
  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(HUSBAND_UID).get());
  await assertFails(husbandDb.collection("users").get());
  await assertFails(husbandDb.collection("users").doc(WIFE_UID).get());
  await assertFails(husbandDb.collection("usernames").get());
  await assertFails(husbandDb.collection("emailLookups").get());

  // Exact get of lookup doc succeeds for authenticated users, exposes only minimal fields
  await assertSucceeds(husbandDb.collection("usernames").doc("nadia_bd").get());
  await assertSucceeds(husbandDb.collection("emailLookups").doc(WIFE_EMAIL_HASH).get());
});

test("Username creation enforces uniqueness and lowercase regex", async () => {
  await seedProfiles();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await assertFails(
    otherDb.collection("usernames").doc("arif_bd").set({
      uid: OTHER_UID,
      firstName: "Imposter",
      username: "arif_bd",
      role: "husband",
      paired: false,
    })
  );
  await assertFails(
    otherDb.collection("usernames").doc("ab").set({
      uid: OTHER_UID,
      firstName: "Short",
      username: "ab",
      role: "husband",
      paired: false,
    })
  );
  await assertSucceeds(
    otherDb.collection("usernames").doc("tanvir_99").set({
      uid: OTHER_UID,
      firstName: "Tanvir",
      username: "tanvir_99",
      role: "husband",
      paired: false,
    })
  );
});

test("Private chat, journal, mood, reports, tasks, checkIns are strictly owner-only", async () => {
  await seedProfiles();
  const past = nowMinus(5000);
  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const wifeDb = testEnv.authenticatedContext(WIFE_UID).firestore();

  await assertSucceeds(
    husbandDb.collection("users").doc(HUSBAND_UID).collection("messages").doc("msg1").set({
      userId: HUSBAND_UID,
      sender: "user",
      text: "Feeling stressed about work.",
      flaggedSafety: false,
      privacyRefusal: false,
      createdAt: past,
    })
  );
  await assertSucceeds(
    husbandDb.collection("users").doc(HUSBAND_UID).collection("journals").doc("j1").set({
      userId: HUSBAND_UID,
      title: "Evening reflection",
      body: "Private note.",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    husbandDb.collection("users").doc(HUSBAND_UID).collection("moods").doc("m1").set({
      userId: HUSBAND_UID,
      score: 4,
      note: "Calm evening",
      createdAt: past,
    })
  );

  // Partner MUST be denied reading or writing any private subcollection
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("messages").get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("messages").doc("msg1").get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("journals").get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("moods").get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("reports").get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("dailyTasks").get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).collection("checkIns").get());
});

test("Pair request flow: create, scope reads, accept/decline/cancel with 24h cooldown", async () => {
  await seedProfiles();
  const past = nowMinus(5000);
  const future24h = new Date(Date.now() + 24 * 60 * 60 * 1000);
  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const wifeDb = testEnv.authenticatedContext(WIFE_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const reqId = `${HUSBAND_UID}_${WIFE_UID}`;

  // Valid opposite-role request succeeds
  await assertSucceeds(
    husbandDb.collection("pairRequests").doc(reqId).set({
      senderUid: HUSBAND_UID,
      senderFirstName: "Arif",
      senderUsername: "arif_bd",
      senderRole: "husband",
      receiverUid: WIFE_UID,
      receiverFirstName: "Nadia",
      receiverUsername: "nadia_bd",
      receiverRole: "wife",
      status: "pending",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Sender & receiver can read scoped queries; third party cannot
  await assertSucceeds(husbandDb.collection("pairRequests").where("senderUid", "==", HUSBAND_UID).get());
  await assertSucceeds(wifeDb.collection("pairRequests").where("receiverUid", "==", WIFE_UID).get());
  await assertFails(otherDb.collection("pairRequests").doc(reqId).get());
  await assertFails(otherDb.collection("pairRequests").get());

  // Same-role request rejected
  await assertFails(
    husbandDb.collection("pairRequests").doc("bad_role").set({
      senderUid: HUSBAND_UID,
      senderFirstName: "Arif",
      senderUsername: "arif_bd",
      senderRole: "husband",
      receiverUid: OTHER_UID,
      receiverFirstName: "Other",
      receiverUsername: "other_user",
      receiverRole: "husband",
      status: "pending",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Receiver declines with 24h resendAfter
  await assertSucceeds(
    wifeDb.collection("pairRequests").doc(reqId).update({
      status: "declined",
      updatedAt: nowMinus(1000),
      respondedAt: nowMinus(1000),
      resendAfter: future24h,
    })
  );

  // Sender CANNOT resend immediately before 24h cooldown
  await assertFails(
    husbandDb.collection("pairRequests").doc(reqId).update({
      status: "pending",
      updatedAt: nowMinus(500),
    })
  );
});

test("Paired couple can read/create neutral shared guidance only", async () => {
  await seedProfiles();
  const past = nowMinus(5000);
  const coupleId = `${HUSBAND_UID}_${WIFE_UID}`;
  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const wifeDb = testEnv.authenticatedContext(WIFE_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await assertSucceeds(
    wifeDb.collection("couples").doc(coupleId).set({
      memberUids: [HUSBAND_UID, WIFE_UID],
      husbandUid: HUSBAND_UID,
      wifeUid: WIFE_UID,
      status: "active",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    husbandDb.collection("couples").doc(coupleId).collection("guidance").doc("g1").set({
      memberUids: [HUSBAND_UID, WIFE_UID],
      title: "Gentle Listening",
      body: "Set aside 15 quiet minutes without phones this evening.",
      createdAt: past,
    })
  );

  await assertSucceeds(
    wifeDb.collection("couples").doc(coupleId).collection("guidance")
      .where("memberUids", "array-contains", WIFE_UID).get()
  );
  await assertFails(otherDb.collection("couples").doc(coupleId).get());
  await assertFails(otherDb.collection("couples").doc(coupleId).collection("guidance").doc("g1").get());
  await assertFails(otherDb.collection("couples").doc(coupleId).collection("guidance").get());
  await assertFails(
    otherDb.collection("couples").doc(coupleId).collection("guidance")
      .where("memberUids", "array-contains", WIFE_UID).get()
  );
});
