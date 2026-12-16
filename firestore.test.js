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
const ADMIN_C_UID = "admin_c_303";
const SUPER_ADMIN_UID = "super_admin_999";
const SUPER_ADMIN_EMAIL = "ssmkhan03@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMosquePayload(ownerUid, status = "PENDING") {
  const now = new Date(Date.now() - 2000);
  return {
    name: "Masjid Al-Noor",
    country: "Pakistan",
    countryCode: "PK",
    province: "Punjab",
    city: "Lahore",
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
      { sessionName: "Session 1", azanTime: "12:30", khutbahTime: "13:00", jamaatTime: "13:30", notes: "Urdu Bayan" },
    ],
    eidSessions: [],
    createdByUid: ownerUid,
    version: 1,
    createdAt: now,
    updatedAt: now,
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

test("Public visitor: can read VERIFIED and PENDING mosques & public schedules, cannot write mosques or schedules", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("mosques").doc("m_verified").set(validMosquePayload(IMAM_A_UID, "VERIFIED"));
    await db.collection("mosques").doc("m_pending").set(validMosquePayload(IMAM_A_UID, "PENDING"));
    await db.collection("mosques").doc("m_suspended").set(validMosquePayload(IMAM_A_UID, "SUSPENDED"));
    await db.collection("prayerSchedules").doc("s_1").set(validSchedulePayload("m_verified", IMAM_A_UID));
  });

  const visitorDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(visitorDb.collection("mosques").doc("m_verified").get());
  await assertSucceeds(visitorDb.collection("mosques").doc("m_pending").get());
  await assertFails(visitorDb.collection("mosques").doc("m_suspended").get());

  // Query aligned with allow list
  await assertSucceeds(
    visitorDb.collection("mosques").where("verificationStatus", "in", ["VERIFIED", "PENDING"]).get()
  );
  // Unfiltered query must fail
  await assertFails(visitorDb.collection("mosques").get());

  // Public schedules
  await assertSucceeds(
    visitorDb.collection("prayerSchedules").where("mosqueId", "==", "m_verified").where("publicVisible", "==", true).get()
  );

  // Visitor cannot modify mosques or schedules
  await assertFails(visitorDb.collection("mosques").doc("m_new").set(validMosquePayload(IMAM_A_UID)));
  await assertFails(visitorDb.collection("mosques").doc("m_verified").update({ name: "Hacked" }));
  await assertFails(visitorDb.collection("prayerSchedules").doc("s_1").update({ sunriseTime: "07:00" }));
});

test("Public visitor: can submit valid mosque suggestion & report, cannot read reports or suggestions", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("mosques").doc("m_1").set(validMosquePayload(IMAM_A_UID, "VERIFIED"));
  });

  const visitorDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    visitorDb.collection("mosqueSuggestions").doc("sug_1").set({
      name: "Masjid Quba",
      country: "Pakistan",
      city: "Karachi",
      address: "Gulshan Block 4",
      latitude: 24.92,
      longitude: 67.09,
      geohash: "tkr9x",
      status: "PENDING",
      createdAt: now,
    })
  );
  await assertFails(visitorDb.collection("mosqueSuggestions").doc("sug_1").get());

  await assertSucceeds(
    visitorDb.collection("mosqueReports").doc("rep_1").set({
      mosqueId: "m_1",
      mosqueName: "Masjid Al-Noor",
      mosqueOwnerUid: IMAM_A_UID,
      reportType: "INCORRECT_TIME",
      description: "Asr Jamaat changed to 16:30",
      status: "OPEN",
      createdAt: now,
    })
  );
  await assertFails(visitorDb.collection("mosqueReports").doc("rep_1").get());
});

test("Privilege escalation prevention: Imam cannot self-assign SUPER_ADMIN, verify own mosque, or edit another Imam's mosque", async () => {
  const imamADb = testEnv.authenticatedContext(IMAM_A_UID, { email: "imama@example.com", email_verified: true }).firestore();
  const imamBDb = testEnv.authenticatedContext(IMAM_B_UID, { email: "imamb@example.com", email_verified: true }).firestore();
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

  // Valid IMAM user create succeeds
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

  // Imam A registers PENDING mosque
  await assertSucceeds(imamADb.collection("mosques").doc("m_a1").set(validMosquePayload(IMAM_A_UID, "PENDING")));

  // Imam A cannot self-verify
  await assertFails(
    imamADb.collection("mosques").doc("m_a1").update({
      verificationStatus: "VERIFIED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Imam B cannot edit Imam A's mosque
  await assertFails(
    imamBDb.collection("mosques").doc("m_a1").update({
      name: "Hijacked Mosque",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Imam A creates schedule for own mosque; Imam B cannot
  await assertSucceeds(imamADb.collection("prayerSchedules").doc("sched_a1").set(validSchedulePayload("m_a1", IMAM_A_UID)));
  await assertFails(imamBDb.collection("prayerSchedules").doc("sched_b1").set(validSchedulePayload("m_a1", IMAM_B_UID)));
});

test("Super-admin security: spoofed unverified email rejected; verified super-admin can approve mosque, assign admin, and write audit log", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("mosques").doc("m_pending").set(validMosquePayload(IMAM_A_UID, "PENDING"));
  });

  // Email spoofing test (email_verified: false MUST fail)
  const spoofedAdminDb = testEnv.authenticatedContext("attacker_uid", {
    email: SUPER_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofedAdminDb.collection("mosques").doc("m_pending").update({
      verificationStatus: "VERIFIED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Real super-admin
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 500);

  await assertSucceeds(superDb.collection("mosques").get());
  await assertSucceeds(
    superDb.collection("mosques").doc("m_pending").update({
      verificationStatus: "VERIFIED",
      verifiedByUid: SUPER_ADMIN_UID,
      adminUids: [ADMIN_C_UID],
      updatedAt: now,
    })
  );

  await assertSucceeds(
    superDb.collection("adminAuditLogs").doc("log_1").set({
      action: "APPROVE_MOSQUE",
      targetType: "mosque",
      targetId: "m_pending",
      actorUid: SUPER_ADMIN_UID,
      actorEmail: SUPER_ADMIN_EMAIL,
      details: "Approved Masjid Al-Noor",
      createdAt: now,
    })
  );

  // Assigned mosque admin can now create/update schedule for m_pending
  const adminCDb = testEnv.authenticatedContext(ADMIN_C_UID).firestore();
  const sched = validSchedulePayload("m_pending", IMAM_A_UID, [ADMIN_C_UID]);
  sched.createdByUid = ADMIN_C_UID;
  await assertSucceeds(adminCDb.collection("prayerSchedules").doc("sched_c1").set(sched));
});
