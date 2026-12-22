const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_001";
const BOB = "bob_uid_002";
const CHARLIE = "charlie_uid_003";

const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const port = parseInt(portStr, 10);

const past = (ms = 5000) => new Date(Date.now() - ms);
const future = (ms = 60000) => new Date(Date.now() + ms);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host, port },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function makeProfile(uid, username, displayName, privateAccount = false) {
  return {
    userId: uid,
    username,
    displayName,
    bio: "Bringing laughs daily!",
    avatarData: "",
    privateAccount,
    followersCount: 0,
    followingCount: 0,
    postsCount: 0,
    createdAt: past(10000),
    updatedAt: past(10000),
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").limit(10).get());
  await assertFails(db.collection("posts").where("authorPrivate", "==", false).get());
  await assertFails(db.collection("stories").where("authorPrivate", "==", false).get());
  await assertFails(db.collection("users").doc(ALICE).set(makeProfile(ALICE, "alice", "Alice")));
});

test("User profile creation, private PII isolation, and follower counter rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  // Valid create (no `id` field)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).set(makeProfile(ALICE, "alice_vibe", "Alice")));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("private").doc("account").set({
      userId: ALICE,
      email: "alice@example.com",
      ageGroup: "UNDER_18",
      themeMode: "DARK",
      notificationsEnabled: true,
      updatedAt: past(1000),
    })
  );

  // Username claim succeeds; list blocked
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_vibe").set({
      userId: ALICE,
      createdAt: past(1000),
    })
  );
  await assertFails(bobDb.collection("usernames").get());

  // Bob can read Alice's public profile & list users with aligned filter, CANNOT read Alice's private PII or unfiltered users
  await assertSucceeds(bobDb.collection("users").doc(ALICE).get());
  await assertSucceeds(bobDb.collection("users").where("followersCount", ">=", 0).limit(60).get());
  await assertFails(bobDb.collection("users").limit(60).get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("private").doc("account").get());

  // Bob cannot edit Alice's bio or username, nor jump followersCount by +5
  await assertFails(aliceDb.collection("users").doc(ALICE).update({ createdAt: past(500), updatedAt: past(500) }));
  await assertFails(bobDb.collection("users").doc(ALICE).update({ bio: "Hacked!", updatedAt: past(500) }));
  await assertFails(bobDb.collection("users").doc(ALICE).update({ followersCount: 5, updatedAt: past(500) }));

  // Bob CAN increment Alice's followersCount by +1 when following
  await assertSucceeds(bobDb.collection("users").doc(ALICE).update({ followersCount: 1, updatedAt: past(500) }));

  // Shadow ghost field rejected
  await assertFails(
    bobDb.collection("users").doc(BOB).set({
      ...makeProfile(BOB, "bob_ok", "Bob"),
      isVerified: true,
    })
  );
});

test("Posts & Reels: public vs private isolation, likes, comments, and future timestamp guard", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  const publicPost = {
    authorId: ALICE,
    authorUsername: "alice_vibe",
    authorDisplayName: "Alice",
    authorAvatarData: "",
    authorPrivate: false,
    mediaType: "VIDEO",
    caption: "Wait for the plot twist!",
    mediaData: "",
    localVideoUri: "content://media/video/1",
    videoDurationSec: 15,
    tags: ["comedy", "reels"],
    likesCount: 0,
    commentsCount: 0,
    sharesCount: 0,
    createdAt: past(8000),
    updatedAt: past(8000),
  };

  const privatePost = { ...publicPost, authorPrivate: true, caption: "Private draft" };

  await assertSucceeds(aliceDb.collection("posts").doc("pub_1").set(publicPost));
  await assertSucceeds(aliceDb.collection("posts").doc("priv_1").set(privatePost));

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("posts").doc("future_1").set({ ...publicPost, createdAt: future() })
  );

  // Public query & own query match Kotlin repository exactly
  await assertSucceeds(bobDb.collection("posts").where("authorPrivate", "==", false).limit(80).get());
  await assertSucceeds(aliceDb.collection("posts").where("authorId", "==", ALICE).limit(50).get());
  // Bob cannot read Alice's private post or run unfiltered list query
  await assertFails(bobDb.collection("posts").doc("priv_1").get());
  await assertFails(bobDb.collection("posts").get());

  // Bob likes & comments on Alice's public post
  await assertSucceeds(
    bobDb.collection("posts").doc("pub_1").collection("likes").doc(BOB).set({
      userId: BOB,
      createdAt: past(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc("pub_1").update({ likesCount: 1, updatedAt: past(1000) })
  );
  await assertFails(
    bobDb.collection("posts").doc("pub_1").update({ likesCount: 10, updatedAt: past(1000) })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc("pub_1").collection("comments").doc("c1").set({
      postId: "pub_1",
      authorId: BOB,
      authorUsername: "bob_vibe",
      authorAvatarData: "",
      text: "Haha best video today!",
      createdAt: past(1000),
    })
  );

  // Bob cannot delete Alice's post
  await assertFails(bobDb.collection("posts").doc("pub_1").delete());
  await assertSucceeds(aliceDb.collection("posts").doc("pub_1").delete());
});

test("Stories: 24h story creation, privacy check, and owner-only delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  const story = {
    authorId: ALICE,
    authorUsername: "alice_vibe",
    authorAvatarData: "",
    authorPrivate: false,
    mediaType: "TEXT",
    caption: "Coffee & comedy!",
    mediaData: "",
    localVideoUri: "",
    accentColorHex: "#7C3AED",
    expiresAtMs: Date.now() + 86_400_000,
    createdAt: past(1000),
  };

  await assertSucceeds(aliceDb.collection("stories").doc("s1").set(story));
  await assertSucceeds(aliceDb.collection("stories").doc("s2").set({ ...story, authorPrivate: true }));
  await assertSucceeds(bobDb.collection("stories").where("authorPrivate", "==", false).limit(60).get());
  await assertFails(bobDb.collection("stories").doc("s2").get());
  await assertFails(bobDb.collection("stories").doc("s1").delete());
  await assertSucceeds(aliceDb.collection("stories").doc("s1").delete());
});

test("Messaging: participant isolation for conversations and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const convId = `${ALICE}_${BOB}`;

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      participantUids: [ALICE, BOB],
      userOneId: ALICE,
      userOneName: "Alice",
      userOneUsername: "alice_vibe",
      userOneAvatar: "",
      userTwoId: BOB,
      userTwoName: "Bob",
      userTwoUsername: "bob_vibe",
      userTwoAvatar: "",
      lastMessageText: "",
      lastMessageSenderId: ALICE,
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );

  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("m1").set({
      conversationId: convId,
      senderId: BOB,
      participantUids: [ALICE, BOB],
      text: "Hey Alice!",
      createdAt: past(1000),
    })
  );

  // Alice & Bob can list messages matching Kotlin query filter; Charlie is blocked from doc read & gets 0 rows on filtered query
  await assertSucceeds(
    aliceDb.collection("conversations").where("participantUids", "array-contains", ALICE).get()
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", ALICE).get()
  );
  await assertFails(charlieDb.collection("conversations").doc(convId).get());
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").doc("m1").get());
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").get());
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", CHARLIE).get()
  );
  if (!charlieSnap.empty) throw new Error("Charlie should receive zero messages");
});

test("Notifications, blocked users, and safety reports are strictly protected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  // Bob creates a LIKE notification for Alice
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE).collection("notifications").doc("n1").set({
      recipientId: ALICE,
      actorId: BOB,
      actorUsername: "bob_vibe",
      actorAvatarData: "",
      type: "LIKE",
      previewText: "liked your vibe",
      targetId: "pub_1",
      readFlag: false,
      createdAt: past(1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE).collection("notifications").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("notifications").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("notifications").doc("n1").update({ readFlag: true })
  );

  // Blocked users strictly owner-only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("blocked").doc(BOB).set({
      blockedUserId: BOB,
      blockedUsername: "bob_vibe",
      createdAt: past(1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE).collection("blocked").get());

  // Safety report: reporter creates OPEN report; others cannot read
  await assertSucceeds(
    aliceDb.collection("reports").doc("r1").set({
      reporterId: ALICE,
      targetType: "POST",
      targetId: "bad_post",
      targetOwnerId: BOB,
      reason: "Spam or scam",
      details: "Repeated spam links",
      status: "OPEN",
      createdAt: past(1000),
    })
  );
  await assertFails(bobDb.collection("reports").doc("r1").get());
  await assertFails(aliceDb.collection("reports").doc("r1").update({ status: "CLOSED" }));
});
