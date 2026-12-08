const crypto = require("crypto");
const { onRequest } = require("firebase-functions/v2/https");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();
const db = getFirestore();

// Значения берутся из functions/.env, который создаёт workflow из GitHub Secrets
// (BOT_USERNAME и BOT_SECRET)
const BOT_USERNAME = () => process.env.BOT_USERNAME;
const LOGIN_TTL_MS = 5 * 60 * 1000;

// ---------- Вход через Telegram-бота ----------

// 1) Приложение: POST /startLogin -> { nonce, link }. Открываете link, откроется бот.
exports.startLogin = onRequest({ cors: true }, async (req, res) => {
  if (req.method !== "POST") return res.status(405).send("POST only");
  const nonce = crypto.randomBytes(16).toString("hex");
  await db.doc(`loginRequests/${nonce}`).set({
    status: "pending",
    createdAt: FieldValue.serverTimestamp(),
  });
  return res.json({ nonce, link: `https://t.me/${BOT_USERNAME()}?start=${nonce}` });
});

// 2) Ваш бот (на вашем хосте), получив "/start <nonce>", вызывает этот адрес:
//    POST /completeLogin  заголовок X-Bot-Secret: <BOT_SECRET>
//    тело: { nonce, tgId, firstName, lastName, username }
exports.completeLogin = onRequest(async (req, res) => {
  if (req.method !== "POST") return res.status(405).send("POST only");
  if (!process.env.BOT_SECRET || req.get("X-Bot-Secret") !== process.env.BOT_SECRET) {
    return res.status(403).send("forbidden");
  }
  const { nonce, tgId, firstName, lastName, username } = req.body || {};
  if (!/^[a-f0-9]{32}$/.test(nonce || "") || !tgId) return res.status(400).send("bad request");

  const ref = db.doc(`loginRequests/${nonce}`);
  const snap = await ref.get();
  const d = snap.exists && snap.data();
  const fresh = d && d.createdAt && Date.now() - d.createdAt.toMillis() < LOGIN_TTL_MS;
  if (!d || d.status !== "pending" || !fresh) return res.json({ ok: false, reason: "expired" });

  const uid = `tg_${tgId}`;
  const token = await getAuth().createCustomToken(uid, { telegram: true });
  await db.doc(`users/${uid}`).set(
    {
      tgId,
      username: username || null,
      name: [firstName, lastName].filter(Boolean).join(" "),
      lastLogin: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );
  await ref.update({ status: "done", token });
  return res.json({ ok: true });
});

// 3) Приложение опрашивает: POST /checkLogin { nonce } -> { status, token? }.
//    Дальше в приложении: FirebaseAuth.signInWithCustomToken(token)
exports.checkLogin = onRequest({ cors: true }, async (req, res) => {
  if (req.method !== "POST") return res.status(405).send("POST only");
  const nonce = req.body && req.body.nonce;
  if (!/^[a-f0-9]{32}$/.test(nonce || "")) return res.status(400).send("bad nonce");
  const ref = db.doc(`loginRequests/${nonce}`);
  const snap = await ref.get();
  if (!snap.exists) return res.json({ status: "expired" });
  const d = snap.data();
  if (d.status === "done") {
    await ref.delete();
    return res.json({ status: "done", token: d.token });
  }
  return res.json({ status: "pending" });
});

// ---------- Push-уведомления (FCM) ----------

exports.registerToken = onRequest({ cors: true }, async (req, res) => {
  if (req.method !== "POST") return res.status(405).send("POST only");
  try {
    const idToken = (req.get("Authorization") || "").replace("Bearer ", "");
    const { uid } = await getAuth().verifyIdToken(idToken);
    const token = req.body && req.body.token;
    if (!token) return res.status(400).send("token required");
    await db.doc(`users/${uid}/tokens/${token}`).set({ createdAt: FieldValue.serverTimestamp() });
    return res.json({ ok: true });
  } catch (e) {
    return res.status(401).send("unauthorized");
  }
});

exports.sendPushOnCreate = onDocumentCreated("notifications/{id}", async (event) => {
  const data = event.data && event.data.data();
  if (!data || !data.userId) return;
  const snap = await db.collection(`users/${data.userId}/tokens`).get();
  const tokens = snap.docs.map((d) => d.id);
  if (!tokens.length) return event.data.ref.update({ status: "no_tokens" });
  const r = await getMessaging().sendEachForMulticast({
    tokens,
    notification: { title: data.title || "", body: data.body || "" },
  });
  const dead = [];
  r.responses.forEach((x, i) => {
    const c = x.error && x.error.code;
    if (c === "messaging/registration-token-not-registered" ||
        c === "messaging/invalid-registration-token") dead.push(tokens[i]);
  });
  await Promise.all(dead.map((t) => db.doc(`users/${data.userId}/tokens/${t}`).delete()));
  return event.data.ref.update({ status: "sent", success: r.successCount, failed: r.failureCount });
});
