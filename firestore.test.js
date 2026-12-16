const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const IMAM_A_UID = "imam_a_101";
const IMAM_B_UID = "imam_b_202";
const USER_V_UID = "visitor_v_404";
const ADMIN_C_UID = "admin_c_303";
const SUPER_ADMIN_UID = "super_admin_999";
const SUPER_ADMIN_EMAIL = "ssmkhan03@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMosquePayload(ownerUid, status = "PENDING", extra = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    name: "Masjid Al-Noor",
    nameLower: "masjid al-noor",
    country: "Pakistan",
    countryCode: "PK",
    province: "Punjab",
    city: "Lahore",
    cityLower: "lahore",
    locality: "Model Town",
    address: "Block C, Model Town, Lahore",
    latitude: 31.4839,
    longitude: 74.3258,
    geohash: "ttsge8z",
    imamName: "Maulana Tariq",
    publicContactNumber: "+923001234567",
    verificationStatus: status,
    ownerUid,
    adminUids: [],
    timezone: "Asia/Karachi",
    createdAt: now,
    updatedAt: now,
    lastScheduleUpdatedAt: now,
    ...extra,
  };
}

function validSchedulePayload(mosqueId, ownerUid, adminUids = []) {
  const now = new Date(Date.now() - 2000);
  return {
    mosqueId,
    ownerUid,
    adminUids,
    publicVisible: true,
    scheduleType: "DAILY",
    label: "Daily Schedule",
    effectiveStartDate: "2026-12-01",
    effectiveEndDate: "2026-12-31",
    timezone: "Asia/Karachi",
    dailyPrayerTimes: {
      fajr: { azan: "05:30", jamaat: "06:00" },
      dhuhr: { azan: "12:30", jamaat: "13:15" },
      asr: { azan: "15:45", jamaat: "16:15" },
      maghrib: { azan: "17:08", jamaat: "17:13" },
      isha: { azan: "18:45", jamaat: "19:30" },
    },
    sunriseTime: "06:48",
    jummahSessions: [
      {
        sessionName: "Session 1",
        azanTime: "12:30",
        khutbahTime: "13:00",
        jamaatTime: "13:30",
        notes: "Urdu Bayan",
      },
    ],
    eidSessions: [],
    createdByUid: ownerUid,
    version: 1,
    createdAt: now,
    updatedAt: now,
  };
}

function validNotificationTokenPayload(userId) {
  return {
    fcmToken: "fcm_token_valid_sample_1234567890",
    userId,
    subscribedMosqueIds: ["m_verified"],
    nearbyAlertsEnabled: true,
    scheduleChangeAlerts: true,
    jummahAlerts: true,
    geohashPrefix: "ttsg",
    updatedAt: new Date(Date.now() - 1000),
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

test("Public visitor: can read VERIFIED mosques and public schedules, CANNOT read PENDING/SUSPENDED mosques or write anything", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("mosques")
      .doc("m_verified")
      .set(validMosquePayload(IMAM_A_UID, "VERIFIED"));
    await db
      .collection("mosques")
      .doc("m_pending")
      .set(validMosquePayload(IMAM_A_UID, "PENDING"));
    await db
      .collection("mosques")
      .doc("m_suspended")
      .set(validMosquePayload(IMAM_A_UID, "SUSPENDED"));
    await db
      .collection("prayerSchedules")
      .doc("s_1")
      .set(validSchedulePayload("m_verified", IMAM_A_UID));
  });

  const visitorDb = testEnv.unauthenticatedContext().firestore();

  // Public directory reads on VERIFIED mosques succeed
  await assertSucceeds(visitorDb.collection("mosques").doc("m_verified").get());
  await assertSucceeds(
    visitorDb
      .collection("mosques")
      .where("verificationStatus", "==", "VERIFIED")
      .orderBy("geohash")
      .startAt("ttsg")
      .endAt("ttsg\uf8ff")
      .limit(20)
      .get()
  );
  await assertSucceeds(
    visitorDb
      .collection("mosques")
      .where("verificationStatus", "==", "VERIFIED")
      .orderBy("nameLower")
      .startAt("masjid")
      .endAt("masjid\uf8ff")
      .limit(20)
      .get()
  );
  await assertSucceeds(
    visitorDb
      .collection("mosques")
      .where("verificationStatus", "==", "VERIFIED")
      .orderBy("lastScheduleUpdatedAt", "desc")
      .limit(20)
      .get()
  );

  // PENDING and SUSPENDED mosques are hidden from public visitors
  await assertFails(visitorDb.collection("mosques").doc("m_pending").get());
  await assertFails(visitorDb.collection("mosques").doc("m_suspended").get());
  await assertFails(
    visitorDb
      .collection("mosques")
      .where("verificationStatus", "in", ["VERIFIED", "PENDING"])
      .get()
  );
  await assertFails(visitorDb.collection("mosques").get());

  // Public schedules succeed with filters matching MosqueRepository
  await assertSucceeds(
    visitorDb
      .collection("prayerSchedules")
      .where("mosqueId", "==", "m_verified")
      .where("publicVisible", "==", true)
      .orderBy("updatedAt", "desc")
      .limit(10)
      .get()
  );
  await assertSucceeds(
    visitorDb
      .collection("prayerSchedules")
      .where("mosqueId", "in", ["m_verified"])
      .where("publicVisible", "==", true)
      .limit(30)
      .get()
  );
  await assertFails(visitorDb.collection("prayerSchedules").get());

  // Unauthenticated visitor cannot write suggestions, reports, tokens, mosques, or schedules
  const now = new Date(Date.now() - 1000);
  await assertFails(
    visitorDb
      .collection("mosques")
      .doc("m_new")
      .set(validMosquePayload(IMAM_A_UID))
  );
  await assertFails(
    visitorDb.collection("mosqueSuggestions").doc("sug_unauth").set({
      name: "Masjid Quba",
      country: "Pakistan",
      city: "Karachi",
      address: "Gulshan Block 4",
      latitude: 24.92,
      longitude: 67.09,
      geohash: "tkr9x",
      status: "PENDING",
      submittedByUid: "anon",
      createdAt: now,
    })
  );
  await assertFails(
    visitorDb.collection("mosqueReports").doc("rep_unauth").set({
      mosqueId: "m_verified",
      mosqueName: "Masjid Al-Noor",
      mosqueOwnerUid: IMAM_A_UID,
      reportType: "INCORRECT_TIME",
      description: "Asr changed",
      reporterUid: "anon",
      status: "OPEN",
      createdAt: now,
    })
  );
  await assertFails(
    visitorDb
      .collection("notificationTokens")
      .doc("tok_unauth")
      .set(validNotificationTokenPayload("anon"))
  );
  await assertFails(visitorDb.collection("users").doc(IMAM_A_UID).get());
  await assertFails(visitorDb.collection("adminAuditLogs").get());
});

test("Notification tokens: strictly user-scoped; cross-user read, spoofed userId, and overwrite fail", async () => {
  const userADb = testEnv.authenticatedContext(USER_V_UID).firestore();
  const userBDb = testEnv.authenticatedContext(IMAM_B_UID).firestore();
  const tokA = `tok_${USER_V_UID}_12345`;

  // Owner can create own notification token
  await assertSucceeds(
    userADb
      .collection("notificationTokens")
      .doc(tokA)
      .set(validNotificationTokenPayload(USER_V_UID))
  );

  // Owner can read own doc and list with userId filter
  await assertSucceeds(userADb.collection("notificationTokens").doc(tokA).get());
  await assertSucceeds(
    userADb
      .collection("notificationTokens")
      .where("userId", "==", USER_V_UID)
      .get()
  );

  // Owner can update own doc while preserving userId
  await assertSucceeds(
    userADb.collection("notificationTokens").doc(tokA).update({
      nearbyAlertsEnabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation & anti-spoofing
  await assertFails(userBDb.collection("notificationTokens").doc(tokA).get());
  await assertFails(userBDb.collection("notificationTokens").get());
  await assertFails(
    userBDb
      .collection("notificationTokens")
      .where("userId", "==", USER_V_UID)
      .get()
  );
  await assertFails(
    userBDb
      .collection("notificationTokens")
      .doc(tokA)
      .update({ nearbyAlertsEnabled: false, updatedAt: new Date(Date.now() - 400) })
  );
  await assertFails(
    userBDb
      .collection("notificationTokens")
      .doc("tok_spoofed")
      .set(validNotificationTokenPayload(USER_V_UID))
  );
  await assertFails(userBDb.collection("notificationTokens").doc(tokA).delete());

  // Owner can delete own doc
  await assertSucceeds(userADb.collection("notificationTokens").doc(tokA).delete());
});

test("Signed-in user: can submit & read own suggestions and reports, CANNOT spoof uid or read others'", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("mosques")
      .doc("m_1")
      .set(validMosquePayload(IMAM_A_UID, "VERIFIED"));
  });

  const userADb = testEnv.authenticatedContext(USER_V_UID).firestore();
  const userBDb = testEnv.authenticatedContext(IMAM_B_UID).firestore();
  const imamADb = testEnv.authenticatedContext(IMAM_A_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Submit suggestion as USER_V_UID
  await assertSucceeds(
    userADb.collection("mosqueSuggestions").doc("sug_1").set({
      name: "Masjid Quba",
      country: "Pakistan",
      city: "Karachi",
      address: "Gulshan Block 4",
      latitude: 24.92,
      longitude: 67.09,
      geohash: "tkr9x",
      status: "PENDING",
      submittedByUid: USER_V_UID,
      createdAt: now,
    })
  );

  // Submitter can read own suggestion; another user cannot
  await assertSucceeds(userADb.collection("mosqueSuggestions").doc("sug_1").get());
  await assertSucceeds(
    userADb
      .collection("mosqueSuggestions")
      .where("submittedByUid", "==", USER_V_UID)
      .orderBy("createdAt", "desc")
      .get()
  );
  await assertFails(userBDb.collection("mosqueSuggestions").doc("sug_1").get());
  await assertFails(userBDb.collection("mosqueSuggestions").get());

  // Spoofed submittedByUid or non-PENDING status fails
  await assertFails(
    userADb.collection("mosqueSuggestions").doc("sug_spoof").set({
      name: "Masjid Quba",
      country: "Pakistan",
      city: "Karachi",
      address: "Gulshan Block 4",
      latitude: 24.92,
      longitude: 67.09,
      geohash: "tkr9x",
      status: "PENDING",
      submittedByUid: IMAM_B_UID,
      createdAt: now,
    })
  );

  // Submit report as USER_V_UID
  await assertSucceeds(
    userADb.collection("mosqueReports").doc("rep_1").set({
      mosqueId: "m_1",
      mosqueName: "Masjid Al-Noor",
      mosqueOwnerUid: IMAM_A_UID,
      reportType: "INCORRECT_TIME",
      description: "Asr Jamaat changed to 16:30",
      reporterUid: USER_V_UID,
      status: "OPEN",
      createdAt: now,
    })
  );

  // Reporter and mosque owner can read; unrelated User B cannot
  await assertSucceeds(userADb.collection("mosqueReports").doc("rep_1").get());
  await assertSucceeds(
    userADb
      .collection("mosqueReports")
      .where("reporterUid", "==", USER_V_UID)
      .orderBy("createdAt", "desc")
      .get()
  );
  await assertSucceeds(
    imamADb
      .collection("mosqueReports")
      .where("mosqueOwnerUid", "==", IMAM_A_UID)
      .orderBy("createdAt", "desc")
      .limit(20)
      .get()
  );
  await assertFails(userBDb.collection("mosqueReports").doc("rep_1").get());

  // Spoofed reporterUid or mismatched mosqueOwnerUid fails
  await assertFails(
    userADb.collection("mosqueReports").doc("rep_spoof").set({
      mosqueId: "m_1",
      mosqueName: "Masjid Al-Noor",
      mosqueOwnerUid: USER_V_UID,
      reportType: "INCORRECT_TIME",
      description: "Fake owner report",
      reporterUid: USER_V_UID,
      status: "OPEN",
      createdAt: now,
    })
  );

  // User favourites isolation
  await assertSucceeds(
    userADb
      .collection("userFavourites")
      .doc(USER_V_UID)
      .collection("mosques")
      .doc("m_1")
      .set({
        mosqueId: "m_1",
        notificationsEnabled: true,
        createdAt: now,
      })
  );
  await assertFails(
    userBDb
      .collection("userFavourites")
      .doc(USER_V_UID)
      .collection("mosques")
      .doc("m_1")
      .get()
  );
});

test("Imam workflows & privilege bounds: owner queries, atomic schedule+history batch, and cross-imam isolation", async () => {
  const imamADb = testEnv
    .authenticatedContext(IMAM_A_UID, { email: "imama@example.com", email_verified: true })
    .firestore();
  const imamBDb = testEnv
    .authenticatedContext(IMAM_B_UID, { email: "imamb@example.com", email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // Cannot create user as SUPER_ADMIN
  await assertFails(
    imamADb.collection("users").doc(IMAM_A_UID).set({
      uid: IMAM_A_UID,
      displayName: "Imam A",
      role: "SUPER_ADMIN",
      preferredLanguage: "ur",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid IMAM profile create
  await assertSucceeds(
    imamADb.collection("users").doc(IMAM_A_UID).set({
      uid: IMAM_A_UID,
      displayName: "Imam A",
      role: "IMAM",
      preferredLanguage: "ur",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot escalate role on update
  await assertFails(
    imamADb.collection("users").doc(IMAM_A_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Imam A registers PENDING mosque (including nameLower & cityLower)
  await assertSucceeds(
    imamADb
      .collection("mosques")
      .doc("m_a1")
      .set(validMosquePayload(IMAM_A_UID, "PENDING"))
  );

  // Imam A can read & query own PENDING mosque; Imam B cannot
  await assertSucceeds(imamADb.collection("mosques").doc("m_a1").get());
  await assertSucceeds(
    imamADb
      .collection("mosques")
      .where("ownerUid", "==", IMAM_A_UID)
      .orderBy("updatedAt", "desc")
      .limit(20)
      .get()
  );
  await assertFails(imamBDb.collection("mosques").doc("m_a1").get());
  await assertFails(
    imamBDb
      .collection("mosques")
      .where("ownerUid", "==", IMAM_A_UID)
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Imam A cannot self-verify
  await assertFails(
    imamADb.collection("mosques").doc("m_a1").update({
      verificationStatus: "VERIFIED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Imam A atomic batch publish (schedule + mosque lastScheduleUpdatedAt + scheduleHistory)
  const batch = imamADb.batch();
  batch.set(
    imamADb.collection("prayerSchedules").doc("sched_a1"),
    validSchedulePayload("m_a1", IMAM_A_UID)
  );
  batch.update(imamADb.collection("mosques").doc("m_a1"), {
    lastScheduleUpdatedAt: new Date(Date.now() - 500),
    updatedAt: new Date(Date.now() - 500),
  });
  batch.set(imamADb.collection("scheduleHistory").doc("hist_a1"), {
    mosqueId: "m_a1",
    scheduleId: "sched_a1",
    ownerUid: IMAM_A_UID,
    adminUids: [],
    previousSummary: "Initial",
    newSummary: "DAILY (Daily Schedule): F=06:00",
    updatedByUid: IMAM_A_UID,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(batch.commit());

  // Imam A schedule & history queries mirror ImamRepository
  await assertSucceeds(
    imamADb
      .collection("prayerSchedules")
      .where("mosqueId", "==", "m_a1")
      .where("ownerUid", "==", IMAM_A_UID)
      .orderBy("updatedAt", "desc")
      .limit(20)
      .get()
  );
  await assertSucceeds(
    imamADb
      .collection("scheduleHistory")
      .where("mosqueId", "==", "m_a1")
      .where("ownerUid", "==", IMAM_A_UID)
      .orderBy("updatedAt", "desc")
      .limit(20)
      .get()
  );

  // Imam B cannot create schedule for Imam A's mosque
  await assertFails(
    imamBDb
      .collection("prayerSchedules")
      .doc("sched_b1")
      .set(validSchedulePayload("m_a1", IMAM_B_UID))
  );
});

test("Super-admin security & batch operations: spoofed email rejected; super-admin paged queries & atomic suggestion approval succeed", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("mosques")
      .doc("m_pending")
      .set(validMosquePayload(IMAM_A_UID, "PENDING"));
    await db.collection("mosqueSuggestions").doc("sug_pending").set({
      name: "Masjid Bilal",
      country: "Pakistan",
      countryCode: "PK",
      province: "Punjab",
      city: "Lahore",
      locality: "DHA",
      address: "Phase 5 DHA, Lahore",
      latitude: 31.469,
      longitude: 74.405,
      geohash: "ttsgec1",
      status: "PENDING",
      submittedByUid: USER_V_UID,
      createdAt: new Date(Date.now() - 2000),
    });
  });

  // Spoofed unverified email MUST fail
  const spoofedAdminDb = testEnv
    .authenticatedContext("attacker_uid", {
      email: SUPER_ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  await assertFails(
    spoofedAdminDb.collection("mosques").doc("m_pending").update({
      verificationStatus: "VERIFIED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bootstrapped super-admin
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, {
      email: SUPER_ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 500);

  // Paged dashboard queries mirror SuperAdminRepository
  await assertSucceeds(
    superDb.collection("mosques").orderBy("updatedAt", "desc").limit(15).get()
  );
  await assertSucceeds(
    superDb.collection("mosqueSuggestions").orderBy("createdAt", "desc").limit(15).get()
  );
  await assertSucceeds(
    superDb.collection("mosqueReports").orderBy("createdAt", "desc").limit(15).get()
  );
  await assertSucceeds(
    superDb.collection("users").orderBy("createdAt", "desc").limit(15).get()
  );
  await assertSucceeds(
    superDb
      .collection("mosqueAdministrators")
      .orderBy("createdAt", "desc")
      .limit(15)
      .get()
  );
  await assertSucceeds(
    superDb.collection("adminAuditLogs").orderBy("createdAt", "desc").limit(15).get()
  );

  // Atomic suggestion approval creates VERIFIED mosque + updates suggestion + writes audit log
  const sugBatch = superDb.batch();
  sugBatch.set(
    superDb.collection("mosques").doc("m_approved_sug"),
    validMosquePayload(SUPER_ADMIN_UID, "VERIFIED", {
      name: "Masjid Bilal",
      nameLower: "masjid bilal",
      verifiedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
      lastScheduleUpdatedAt: now,
    })
  );
  sugBatch.update(superDb.collection("mosqueSuggestions").doc("sug_pending"), {
    status: "APPROVED",
    reviewedByUid: SUPER_ADMIN_UID,
    reviewNotes: "Verified by community review",
  });
  sugBatch.set(superDb.collection("adminAuditLogs").doc("log_sug"), {
    action: "APPROVE_SUGGESTION",
    targetType: "mosqueSuggestion",
    targetId: "sug_pending",
    actorUid: SUPER_ADMIN_UID,
    actorEmail: SUPER_ADMIN_EMAIL,
    details: "Approved suggestion Masjid Bilal",
    createdAt: now,
  });
  await assertSucceeds(sugBatch.commit());

  // Assign mosque admin & test assigned admin query
  await assertSucceeds(
    superDb.collection("mosques").doc("m_pending").update({
      verificationStatus: "VERIFIED",
      verifiedByUid: SUPER_ADMIN_UID,
      adminUids: [ADMIN_C_UID],
      updatedAt: now,
    })
  );

  const adminCDb = testEnv.authenticatedContext(ADMIN_C_UID).firestore();
  await assertSucceeds(
    adminCDb
      .collection("mosques")
      .where("adminUids", "array-contains", ADMIN_C_UID)
      .orderBy("updatedAt", "desc")
      .limit(20)
      .get()
  );
  const sched = validSchedulePayload("m_pending", IMAM_A_UID, [ADMIN_C_UID]);
  sched.createdByUid = ADMIN_C_UID;
  await assertSucceeds(
    adminCDb.collection("prayerSchedules").doc("sched_c1").set(sched)
  );
});

test("Negative bounds: future timestamps, oversized fields, ghost keys, and @DocumentId keys are rejected", async () => {
  const imamADb = testEnv.authenticatedContext(IMAM_A_UID).firestore();
  const future = new Date(Date.now() + 120000);

  // Tampered future timestamp
  await assertFails(
    imamADb.collection("mosques").doc("m_future").set(
      validMosquePayload(IMAM_A_UID, "PENDING", {
        createdAt: future,
        updatedAt: future,
        lastScheduleUpdatedAt: future,
      })
    )
  );

  // Extra unexpected ghost key & @DocumentId 'id' field
  await assertFails(
    imamADb.collection("mosques").doc("m_ghost").set(
      validMosquePayload(IMAM_A_UID, "PENDING", {
        id: "m_ghost",
      })
    )
  );
  await assertFails(
    imamADb.collection("mosques").doc("m_extra").set(
      validMosquePayload(IMAM_A_UID, "PENDING", {
        shadowRole: "ADMIN",
      })
    )
  );

  // Oversized name (> 140 chars)
  await assertFails(
    imamADb.collection("mosques").doc("m_long").set(
      validMosquePayload(IMAM_A_UID, "PENDING", {
        name: "A".repeat(145),
      })
    )
  );
});
