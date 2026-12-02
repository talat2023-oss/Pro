const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_talat_uid";
const EMP_441_UID = "emp_441_uid";
const OTHER_EMP_UID = "emp_601_uid";
const ADMIN_HASH = "fcd346a681bb89ff18b9d4bea4570ae2812a0483c4e2e3c4daaeabf0e1f8c15a";
const EMP_441_HASH = "a".repeat(64);
const EMP_601_HASH = "b".repeat(64);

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

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "talat2023@gmail.com",
    email_verified: true,
  });
}

function emp441Context() {
  return testEnv.authenticatedContext(EMP_441_UID, {
    email: "employee441@gmail.com",
    email_verified: true,
  });
}

function emp601Context() {
  return testEnv.authenticatedContext(OTHER_EMP_UID, {
    email: "employee601@gmail.com",
    email_verified: true,
  });
}

test("Unauthenticated user cannot read or write employee accounts or leave requests", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("employee_accounts").get());
  await assertFails(unauthDb.collection("leave_requests").get());
  await assertFails(
    unauthDb.collection("admins").doc(ADMIN_UID).set({
      email: "talat2023@gmail.com",
      adminCode: "1001",
      displayName: "Admin",
      passwordHash: ADMIN_HASH,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Bootstrapped Admin registers with code 1001 and cannot register with old code 441", async () => {
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      email: "talat2023@gmail.com",
      adminCode: "441",
      displayName: "Admin",
      passwordHash: ADMIN_HASH,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      email: "talat2023@gmail.com",
      adminCode: "1001",
      displayName: "Admin",
      passwordHash: ADMIN_HASH,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("user_links").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      role: "ADMIN",
      employeeCode: "1001",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Non-admin employee cannot elevate to Admin using code 1001", async () => {
  const empDb = emp441Context().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    empDb.collection("admins").doc(EMP_441_UID).set({
      email: "employee441@gmail.com",
      adminCode: "1001",
      displayName: "Fake Admin",
      passwordHash: ADMIN_HASH,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    empDb.collection("user_links").doc(EMP_441_UID).set({
      userId: EMP_441_UID,
      role: "ADMIN",
      employeeCode: "1001",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Admin creates employee 441 and blocks reserved admin code 1001; employee 441 claims & submits leave with different email", async () => {
  const adminDb = adminContext().firestore();
  const emp441Db = emp441Context().firestore();
  const emp601Db = emp601Context().firestore();
  const now = new Date(Date.now() - 2000);

  // Code 1001 must NOT be allowed as an employee account
  await assertFails(
    adminDb.collection("employee_accounts").doc("1001").set({
      employeeCode: "1001",
      localEmployeeId: 99,
      employeeName: "Reserved",
      department: "IT",
      jobTitle: "Staff",
      active: true,
      claimedUid: "",
      passwordHash: "",
      resetVersion: 0,
      canEditSalary: false,
      photoBase64: "",
      section: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Code 441 IS allowed as a normal employee account
  await assertSucceeds(
    adminDb.collection("employee_accounts").doc("441").set({
      employeeCode: "441",
      localEmployeeId: 12,
      employeeName: "Employee 441",
      department: "Operations",
      jobTitle: "Technician",
      active: true,
      claimedUid: "",
      passwordHash: "",
      resetVersion: 0,
      canEditSalary: false,
      photoBase64: "",
      section: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Employee 441 (different email) claims account 441 and links UID
  await assertSucceeds(
    emp441Db.collection("employee_accounts").doc("441").update({
      claimedUid: EMP_441_UID,
      passwordHash: EMP_441_HASH,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    emp441Db.collection("user_links").doc(EMP_441_UID).set({
      userId: EMP_441_UID,
      role: "EMPLOYEE",
      employeeCode: "441",
      createdAt: now,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Employee 441 submits an UNASSIGNED leave request
  await assertSucceeds(
    emp441Db.collection("leave_requests").doc("441_2026_11_27_abc").set({
      employeeCode: "441",
      employeeName: "Employee 441",
      employeeUid: EMP_441_UID,
      leaveType: "UNASSIGNED",
      startDate: "2026-11-27",
      endDate: "2026-11-27",
      daysCount: 1,
      reason: "Casual test",
      status: "PENDING",
      adminReply: "",
      reviewedByUid: "",
      reviewedByName: "",
      reviewedAtMs: 0,
      exceptionOverride: false,
      lastEditedByName: "",
      lastEditedAtMs: 0,
      editHistory: "",
      createdByRole: "EMPLOYEE",
      createdAt: now,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Employee 441 queries own leave_requests, balances, salary profile
  await assertSucceeds(
    emp441Db.collection("leave_requests").where("employeeCode", "==", "441").get()
  );
  await assertSucceeds(
    emp441Db.collection("salary_profiles_cloud").doc("441").get()
  );

  // Another employee (601) cannot read employee 441's leave requests or claim 441
  await assertFails(
    emp601Db.collection("leave_requests").doc("441_2026_11_27_abc").get()
  );
  await assertFails(
    emp601Db.collection("employee_accounts").doc("441").update({
      claimedUid: OTHER_EMP_UID,
      passwordHash: EMP_601_HASH,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
