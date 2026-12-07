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
const ALICE_EMAIL = "alice@devteam.io";
const BOB_UID = "bob_uid_456";
const BOB_EMAIL = "bob@devteam.io";
const EVE_UID = "eve_uid_789";
const EVE_EMAIL = "eve@attacker.io";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated requests are denied on all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("workspaces").get());
  await assertFails(unauthDb.collection("workspaceInvites").get());
  await assertFails(
    unauthDb.collection("workspaces").doc("ws_1").set({
      ownerId: ALICE_UID,
      name: "Unauth",
      slug: "unauth",
      keyFingerprint: "SHA256:ABCD",
      memberUids: [ALICE_UID],
      pendingMemberEmails: [],
      memberCount: 1,
      secretCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile: owner CRUD succeeds, cross-user PII read fails, shadow field fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: ALICE_EMAIL,
      displayName: "Alice Dev",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Workspace & secrets: Kotlin-aligned create/query/update/delete + cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID, { email: EVE_EMAIL, email_verified: true }).firestore();
  const created = new Date(Date.now() - 5000);

  // Create workspace (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("workspaces").doc("ws_core").set({
      ownerId: ALICE_UID,
      name: "Core API",
      slug: "core-api",
      description: "Production backend secrets",
      keyFingerprint: "AES256:9F4A12B8",
      memberUids: [ALICE_UID],
      pendingMemberEmails: [],
      memberCount: 1,
      secretCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject extra `id` field
  await assertFails(
    aliceDb.collection("workspaces").doc("ws_bad").set({
      id: "ws_bad",
      ownerId: ALICE_UID,
      name: "Bad",
      slug: "bad",
      keyFingerprint: "AES256:1111",
      memberUids: [ALICE_UID],
      pendingMemberEmails: [],
      memberCount: 1,
      secretCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Query aligned with allow list: array-contains on memberUids
  await assertSucceeds(
    aliceDb.collection("workspaces").where("memberUids", "array-contains", ALICE_UID).get()
  );
  // Unfiltered list fails
  await assertFails(aliceDb.collection("workspaces").get());
  // Non-member Eve fails
  await assertFails(eveDb.collection("workspaces").doc("ws_core").get());

  // Create AES-256 encrypted secret in subcollection
  const secretRef = aliceDb.collection("workspaces").doc("ws_core").collection("secrets").doc("sec_1");
  await assertSucceeds(
    secretRef.set({
      workspaceId: "ws_core",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      keyName: "STRIPE_SECRET_KEY",
      encryptedValue: "v1:YWJjZGVmZ2hpams=:Y2lwaGVydGV4dA==",
      environment: "PRODUCTION",
      category: "API_KEY",
      note: "Live checkout key",
      version: 1,
      updatedByEmail: ALICE_EMAIL,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Subcollection query aligned with memberUids
  await assertSucceeds(
    aliceDb.collection("workspaces").doc("ws_core").collection("secrets")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Partial update on secret succeeds
  await assertSucceeds(
    secretRef.update({
      encryptedValue: "v1:MTIzNDU2Nzg5MDEy:bmV3Y2lwaGVy",
      version: 2,
      updatedByEmail: ALICE_EMAIL,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    secretRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Eve cannot read or write secret
  await assertFails(eveDb.collection("workspaces").doc("ws_core").collection("secrets").doc("sec_1").get());
  await assertFails(
    eveDb.collection("workspaces").doc("ws_core").collection("secrets").doc("sec_eve").set({
      workspaceId: "ws_core",
      ownerId: EVE_UID,
      memberUids: [EVE_UID],
      keyName: "HACKED",
      encryptedValue: "v1:aa:bb",
      environment: "PRODUCTION",
      category: "OTHER",
      version: 1,
      updatedByEmail: EVE_EMAIL,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Team invites, sync targets, and immutable audit logs enforce rules and email verification", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const spoofBobDb = testEnv.authenticatedContext(EVE_UID, { email: BOB_EMAIL, email_verified: false }).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("workspaces").doc("ws_team").set({
      ownerId: ALICE_UID,
      name: "Team Vault",
      slug: "team-vault",
      keyFingerprint: "AES256:AABBCCDD",
      memberUids: [ALICE_UID],
      pendingMemberEmails: [BOB_EMAIL],
      memberCount: 1,
      secretCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invite doc
  await assertSucceeds(
    aliceDb.collection("workspaceInvites").doc("inv_1").set({
      workspaceId: "ws_team",
      workspaceName: "Team Vault",
      ownerId: ALICE_UID,
      inviterEmail: ALICE_EMAIL,
      inviteeEmail: BOB_EMAIL,
      role: "DEVELOPER",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Spoofed unverified email cannot query or accept invite
  await assertFails(
    spoofBobDb.collection("workspaceInvites").where("inviteeEmail", "==", BOB_EMAIL).get()
  );
  await assertFails(
    spoofBobDb.collection("workspaces").doc("ws_team").update({
      memberUids: [ALICE_UID, EVE_UID],
      memberCount: 2,
      pendingMemberEmails: [],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified Bob can query invites and join workspace
  await assertSucceeds(
    bobDb.collection("workspaceInvites").where("inviteeEmail", "==", BOB_EMAIL).get()
  );
  await assertSucceeds(
    bobDb.collection("workspaces").doc("ws_team").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      pendingMemberEmails: [],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // SyncTarget creation and update
  const targetRef = aliceDb.collection("workspaces").doc("ws_team").collection("syncTargets").doc("tgt_1");
  await assertSucceeds(
    targetRef.set({
      workspaceId: "ws_team",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      provider: "GITHUB_ACTIONS",
      targetName: "acme/api-server",
      environment: "PRODUCTION",
      syncStatus: "SYNCED",
      syncedSecretCount: 4,
      lastSyncedAt: new Date(Date.now() - 1000),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Audit log is append-only (create succeeds, update/delete fail)
  const logRef = aliceDb.collection("workspaces").doc("ws_team").collection("auditLogs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      workspaceId: "ws_team",
      actorUid: ALICE_UID,
      actorEmail: ALICE_EMAIL,
      memberUids: [ALICE_UID, BOB_UID],
      action: "PIPELINE_SYNCED",
      targetLabel: "acme/api-server (PRODUCTION)",
      detail: "Synced 4 encrypted secrets to GitHub Actions",
      createdAt: created,
    })
  );
  await assertFails(logRef.update({ detail: "Tampered" }));
  await assertFails(logRef.delete());
});
