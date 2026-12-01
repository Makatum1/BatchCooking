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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPreferences(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "María García",
    weeklyBudget: 85.0,
    currency: "EUR",
    servings: 3,
    daysCount: 7,
    dietType: "Mediterránea",
    goal: "Equilibrada y económica",
    maxPrepMinutes: 30,
    skillLevel: "Intermedio",
    batchCooking: true,
    mealSlots: ["Desayuno", "Comida", "Cena"],
    allergies: ["Frutos secos"],
    dislikes: ["Cilantro", "Aceitunas"],
    appliances: ["Airfryer", "Horno"],
    preferredSupermarket: "SuperDumbo",
    createdAt: now,
    updatedAt: now,
  };
}

function validMeal(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    dayIndex: 0,
    dayName: "Lunes",
    mealType: "Comida",
    title: "Salmón al limón con quinoa y calabacín",
    description: "Plato mediterráneo equilibrado listo en 25 minutos.",
    prepMinutes: 25,
    servings: 3,
    estimatedCost: 12.5,
    calories: 520,
    proteinGrams: 36,
    carbsGrams: 44,
    fatGrams: 21,
    tags: ["Mediterránea", "Alta proteína"],
    ingredients: ["450g salmón fresco", "200g quinoa", "1 calabacín", "1 limón"],
    steps: [
      "Lava y cuece la quinoa durante 15 minutos.",
      "Saltea el calabacín con aceite de oliva.",
      "Dora el salmón 4 minutos por cada lado con zumo de limón.",
    ],
    chefTip: "Guarda una porción extra de quinoa para la ensalada del martes.",
    favorite: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validShoppingItem(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Salmón fresco",
    quantity: "450g",
    category: "Carnes y Pescados",
    supermarket: "LESCO",
    estimatedPrice: 8.9,
    purchased: false,
    fromPlan: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validPantryItem(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Aceite de oliva virgen extra",
    quantity: "1 botella",
    category: "Despensa y Granos",
    createdAt: now,
    updatedAt: now,
  };
}

function validSavedRecipe(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "Salmón al limón con quinoa",
    description: "Receta rápida mediterránea.",
    mealType: "Comida",
    prepMinutes: 25,
    servings: 3,
    estimatedCost: 12.5,
    calories: 520,
    proteinGrams: 36,
    carbsGrams: 44,
    fatGrams: 21,
    tags: ["Mediterránea"],
    ingredients: ["450g salmón", "200g quinoa"],
    steps: ["Cocinar la quinoa", "Plancha el salmón"],
    chefTip: "Añade ralladura de limón al final.",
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validPreferences(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("meals").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("shopping_items").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("pantry_items").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get());
});

test("User preferences: owner create, partial update, reject ghost/immutable/invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validPreferences(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update of mutable preferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weeklyBudget: 100.0,
      servings: 4,
      dietType: "Vegetariana",
      allergies: ["Gluten", "Lactosa"],
      preferredSupermarket: "Mercadona",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject modifying immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid currency
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      currency: "BTC",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weeklyBudget: 90.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject listing /users root collection
  await assertFails(aliceDb.collection("users").get());
});

test("Meals subcollection: owner CRUD, favorite toggle, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_mon_lunch").set(
      validMeal(ALICE_UID, created)
    )
  );

  // Owner list query matches Kotlin repository
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("meals").get());

  // Partial favorite toggle
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_mon_lunch").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra `id` field matching @DocumentId exclusion rule
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_bad").set({
      ...validMeal(ALICE_UID, created),
      id: "meal_bad",
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("meals").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_mon_lunch").update({
      favorite: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_mon_lunch").delete()
  );
});

test("Shopping list, pantry, and favorites: owner CRUD and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Shopping item
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").doc("shop_1").set(
      validShoppingItem(ALICE_UID, created)
    )
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").doc("shop_1").update({
      purchased: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shopping_items").get());

  // Pantry item
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pantry_items").doc("pantry_1").set(
      validPantryItem(ALICE_UID, created)
    )
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("pantry_items").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("pantry_items").doc("pantry_1").delete()
  );

  // Saved favorite recipe
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("fav_1").set(
      validSavedRecipe(ALICE_UID, created)
    )
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("fav_1").delete()
  );
});
