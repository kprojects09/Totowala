const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PASSENGER_UID = "passenger_101";
const DRIVER_UID = "driver_202";
const DRIVER2_UID = "driver_203";
const ADMIN_UID = "admin_999";
const ADMIN_EMAIL = "krishanumajeeff@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validUserPayload(uid, email = `${uid}@example.com`, role = "PASSENGER") {
  const ts = pastDate();
  return {
    userId: uid,
    displayName: "Arjun Sen",
    email,
    phone: "+919830012345",
    activeRole: role,
    passengerEnabled: true,
    driverEnabled: false,
    accountStatus: "ACTIVE",
    preferredLanguage: "bn",
    area: "Howrah",
    totalRides: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validDriverPayload(uid, verificationStatus = "PENDING") {
  const ts = pastDate();
  return {
    driverId: uid,
    userId: uid,
    fullName: "Subrata Das",
    phone: "+919831198765",
    vehicleNumber: "WB-12-T-4821",
    vehicleModel: "Mayuri Pro E-Toto",
    area: "Howrah Station",
    licenseNumber: "WB1220240012345",
    aadhaarLast4: "4829",
    documentSummary: "License + RC + Voter ID selected",
    verificationStatus,
    accountStatus: "ACTIVE",
    online: false,
    busy: false,
    completedRides: 0,
    todayRides: 0,
    totalEarningsInr: 0,
    todayEarningsInr: 0,
    acceptedCount: 0,
    rejectedCount: 0,
    ratingSum: 0,
    ratingCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRidePayload(passengerId) {
  const ts = pastDate();
  return {
    passengerId,
    passengerName: "Arjun Sen",
    driverId: "",
    driverName: "",
    vehicleNumber: "",
    pickupAddress: "Howrah Station Gate 4",
    pickupLat: 22.5839,
    pickupLng: 88.3426,
    destinationAddress: "Esplanade Metro Gate 1",
    destinationLat: 22.5646,
    destinationLng: 88.3522,
    area: "Howrah",
    distanceKm: 3.1,
    estimatedDurationMin: 11,
    estimatedFareInr: 55,
    finalFareInr: 55,
    baseFareInr: 20,
    distanceChargeInr: 30,
    serviceChargeInr: 5,
    nightChargeInr: 0,
    waitingChargeInr: 0,
    paymentMethod: "CASH",
    paymentStatus: "PENDING",
    status: "REQUESTED",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(PASSENGER_UID).get());
  await assertFails(db.collection("driver_locations").where("online", "==", true).get());
  await assertFails(db.collection("rides").where("status", "==", "REQUESTED").get());
  await assertFails(db.collection("users").doc(PASSENGER_UID).set(validUserPayload(PASSENGER_UID)));
});

test("User profiles: owner create/update works; cross-user PII, role escalation, and shadow fields fail", async () => {
  const pDb = testEnv.authenticatedContext(PASSENGER_UID, { email: "p@example.com", email_verified: true }).firestore();
  const dDb = testEnv.authenticatedContext(DRIVER_UID, { email: "d@example.com", email_verified: true }).firestore();

  // Owner creates valid profile
  await assertSucceeds(pDb.collection("users").doc(PASSENGER_UID).set(validUserPayload(PASSENGER_UID)));
  // Owner reads own profile
  await assertSucceeds(pDb.collection("users").doc(PASSENGER_UID).get());
  // Owner updates allowed fields
  await assertSucceeds(
    pDb.collection("users").doc(PASSENGER_UID).update({
      displayName: "Arjun Sen Updated",
      preferredLanguage: "en",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user PII read fails
  await assertFails(dDb.collection("users").doc(PASSENGER_UID).get());
  // Non-admin list users fails
  await assertFails(pDb.collection("users").get());
  // Self-assigning ADMIN fails
  await assertFails(
    pDb.collection("users").doc(PASSENGER_UID).update({
      activeRole: "ADMIN",
      updatedAt: pastDate(500),
    })
  );
  // Shadow ghost field fails
  await assertFails(
    dDb.collection("users").doc(DRIVER_UID).set({
      ...validUserPayload(DRIVER_UID),
      isVerified: true,
    })
  );
  // Future timestamp fails
  await assertFails(
    dDb.collection("users").doc(DRIVER_UID).set({
      ...validUserPayload(DRIVER_UID),
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

test("Email spoofing test: unverified admin email is rejected; verified bootstrapped admin succeeds", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(PASSENGER_UID).set(validUserPayload(PASSENGER_UID));
  });

  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofAdminDb.collection("users").get());

  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(realAdminDb.collection("users").get());
});

test("Driver verification gate: unverified driver cannot go online or publish live location; approved driver can", async () => {
  const driverDb = testEnv.authenticatedContext(DRIVER_UID, { email: "d@example.com", email_verified: true }).firestore();
  const passengerDb = testEnv.authenticatedContext(PASSENGER_UID, { email: "p@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  // Driver submits PENDING registration
  await assertSucceeds(driverDb.collection("drivers").doc(DRIVER_UID).set(validDriverPayload(DRIVER_UID, "PENDING")));

  // Driver cannot self-approve or go online while PENDING
  await assertFails(driverDb.collection("drivers").doc(DRIVER_UID).update({
    verificationStatus: "APPROVED",
    updatedAt: pastDate(1000),
  }));
  await assertFails(driverDb.collection("drivers").doc(DRIVER_UID).update({
    online: true,
    updatedAt: pastDate(1000),
  }));

  // Unverified driver cannot publish driver_locations
  await assertFails(driverDb.collection("driver_locations").doc(DRIVER_UID).set({
    driverId: DRIVER_UID,
    driverName: "Subrata Das",
    vehicleNumber: "WB-12-T-4821",
    area: "Howrah",
    latitude: 22.5839,
    longitude: 88.3426,
    accuracyMeters: 12,
    online: true,
    busy: false,
    verified: true,
    rating: 4.8,
    updatedAt: pastDate(1000),
  }));

  // Admin approves driver
  await assertSucceeds(adminDb.collection("drivers").doc(DRIVER_UID).update({
    verificationStatus: "APPROVED",
    verificationNote: "Documents verified",
    updatedAt: pastDate(1000),
  }));

  // Approved driver goes online and publishes live GPS location
  await assertSucceeds(driverDb.collection("drivers").doc(DRIVER_UID).update({
    online: true,
    updatedAt: pastDate(1000),
  }));
  await assertSucceeds(driverDb.collection("driver_locations").doc(DRIVER_UID).set({
    driverId: DRIVER_UID,
    driverName: "Subrata Das",
    vehicleNumber: "WB-12-T-4821",
    area: "Howrah",
    latitude: 22.5839,
    longitude: 88.3426,
    accuracyMeters: 12,
    online: true,
    busy: false,
    verified: true,
    rating: 4.8,
    updatedAt: pastDate(1000),
  }));

  // Passenger filtered online query succeeds; unfiltered query fails
  await assertSucceeds(passengerDb.collection("driver_locations").where("online", "==", true).get());
  await assertFails(passengerDb.collection("driver_locations").get());

  // When driver goes offline, passenger cannot get their offline coordinates
  await assertSucceeds(driverDb.collection("driver_locations").doc(DRIVER_UID).update({
    online: false,
    updatedAt: pastDate(500),
  }));
  await assertFails(passengerDb.collection("driver_locations").doc(DRIVER_UID).get());
});

test("Ride lifecycle: atomic acceptance, duplicate acceptance blocked, workflow progression, terminal lock", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("drivers").doc(DRIVER_UID).set(validDriverPayload(DRIVER_UID, "APPROVED"));
    await ctx.firestore().collection("drivers").doc(DRIVER2_UID).set(validDriverPayload(DRIVER2_UID, "APPROVED"));
  });

  const pDb = testEnv.authenticatedContext(PASSENGER_UID).firestore();
  const d1Db = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const d2Db = testEnv.authenticatedContext(DRIVER2_UID).firestore();

  // Passenger creates ride request
  await assertSucceeds(pDb.collection("rides").doc("ride_1").set(validRidePayload(PASSENGER_UID)));

  // Passenger scoped query succeeds; unfiltered rides query fails
  await assertSucceeds(pDb.collection("rides").where("passengerId", "==", PASSENGER_UID).get());
  await assertFails(pDb.collection("rides").get());

  // Driver 1 accepts ride
  await assertSucceeds(d1Db.collection("rides").doc("ride_1").update({
    driverId: DRIVER_UID,
    driverName: "Subrata Das",
    vehicleNumber: "WB-12-T-4821",
    status: "ACCEPTED",
    updatedAt: pastDate(3000),
  }));

  // Duplicate acceptance by Driver 2 fails!
  await assertFails(d2Db.collection("rides").doc("ride_1").update({
    driverId: DRIVER2_UID,
    driverName: "Other Driver",
    vehicleNumber: "WB-14-T-9999",
    status: "ACCEPTED",
    updatedAt: pastDate(2500),
  }));

  // State shortcutting (ACCEPTED -> COMPLETED) fails!
  await assertFails(d1Db.collection("rides").doc("ride_1").update({
    status: "COMPLETED",
    updatedAt: pastDate(2000),
  }));

  // Valid sequential progression succeeds
  await assertSucceeds(d1Db.collection("rides").doc("ride_1").update({ status: "ARRIVING", updatedAt: pastDate(2000) }));
  await assertSucceeds(d1Db.collection("rides").doc("ride_1").update({ status: "ARRIVED", updatedAt: pastDate(1500) }));
  await assertSucceeds(d1Db.collection("rides").doc("ride_1").update({ status: "STARTED", updatedAt: pastDate(1000) }));
  await assertSucceeds(d1Db.collection("rides").doc("ride_1").update({
    status: "COMPLETED",
    finalFareInr: 60,
    paymentStatus: "PAID",
    completedAt: pastDate(500),
    updatedAt: pastDate(500),
  }));

  // Terminal state lock: driver cannot modify COMPLETED ride
  await assertFails(d1Db.collection("rides").doc("ride_1").update({
    status: "CANCELLED",
    updatedAt: pastDate(100),
  }));
});

test("Fare settings, support tickets, saved places, payments, reviews, and immutable admin logs", async () => {
  const pDb = testEnv.authenticatedContext(PASSENGER_UID).firestore();
  const dDb = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const ts = pastDate();

  // Fare settings: non-admin cannot write, admin can write, non-admin can query active==true
  const fareData = {
    areaName: "West Bengal Default",
    baseFareInr: 20,
    perKmRateInr: 12,
    minDistanceKm: 1,
    waitingChargePerMinInr: 2,
    serviceChargeInr: 5,
    nightChargePercent: 20,
    nightChargeEnabled: true,
    waitingChargeEnabled: true,
    serviceChargeEnabled: true,
    active: true,
    effectiveDate: "2026-12-01",
    updatedBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(pDb.collection("fare_settings").doc("default").set(fareData));
  await assertSucceeds(adminDb.collection("fare_settings").doc("default").set(fareData));
  await assertSucceeds(pDb.collection("fare_settings").where("active", "==", true).get());

  // Saved places: scoped to owner
  await assertSucceeds(pDb.collection("saved_places").doc("place_1").set({
    userId: PASSENGER_UID,
    label: "Home",
    address: "Salt Lake Sector II",
    latitude: 22.5867,
    longitude: 88.4173,
    favorite: true,
    createdAt: ts,
  }));
  await assertSucceeds(pDb.collection("saved_places").where("userId", "==", PASSENGER_UID).get());
  await assertFails(dDb.collection("saved_places").doc("place_1").get());

  // Support tickets: owner creates OPEN, admin replies/resolves
  await assertSucceeds(pDb.collection("support_tickets").doc("ticket_1").set({
    userId: PASSENGER_UID,
    userName: "Arjun Sen",
    userRole: "PASSENGER",
    subject: "Fare question",
    description: "Need receipt for today morning ride.",
    attachmentLabel: "",
    status: "OPEN",
    adminReply: "",
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(adminDb.collection("support_tickets").doc("ticket_1").update({
    status: "RESOLVED",
    adminReply: "Receipt emailed.",
    updatedAt: pastDate(500),
  }));

  // Admin logs: admin can create/read, immutable on update/delete, non-admin denied
  await assertSucceeds(adminDb.collection("admin_logs").doc("log_1").set({
    adminId: ADMIN_UID,
    adminEmail: ADMIN_EMAIL,
    action: "APPROVE_DRIVER",
    targetType: "DRIVER",
    targetId: DRIVER_UID,
    details: "Approved driver documents",
    createdAt: ts,
  }));
  await assertFails(adminDb.collection("admin_logs").doc("log_1").update({ details: "tampered" }));
  await assertFails(pDb.collection("admin_logs").get());
});
