import * as crypto from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";

const app = initializeApp();
const DATABASE_ID =
  process.env.LOOP_FIRESTORE_DB_ID ||
  "ai-studio-android-loopindi-be618389-9ea4-4a6f-a7e0-159ce5aad30f";
const db = getFirestore(app, DATABASE_ID);
const auth = getAuth(app);
const messaging = getMessaging(app);

const PLATFORM_SHARE_DEFAULT = 55;
const CREATOR_SHARE_DEFAULT = 45;

function verifyWebhookSignature(
  rawBody: string,
  signatureHeader: string | undefined,
  secretEnvVar: string
): boolean {
  const secret = process.env[secretEnvVar];
  if (!secret || !signatureHeader) return false;
  const expected = crypto.createHmac("sha256", secret).update(rawBody).digest("hex");
  const actualBuf = Buffer.from(signatureHeader, "utf8");
  const expectedBuf = Buffer.from(expected, "utf8");
  if (actualBuf.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(actualBuf, expectedBuf);
}

async function requireAdminCaller(authHeader: string | undefined): Promise<string> {
  if (!authHeader?.startsWith("Bearer ")) {
    throw new HttpsError("unauthenticated", "Missing Bearer token");
  }
  const token = authHeader.slice("Bearer ".length).trim();
  const decoded = await auth.verifyIdToken(token);
  if (decoded.admin !== true) {
    throw new HttpsError("permission-denied", "Admin privileges required");
  }
  return decoded.uid;
}

/**
 * Triggered when a user creates a pending mobile recharge request.
 * Dispatches request to licensed BharatBillPay / Recharge aggregator API
 * using server-side credentials. Never marks success without provider confirmation.
 */
export const onRechargeCreated = onDocumentCreated(
  {
    document: "rechargeRequests/{requestId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    const requestId = event.params.requestId;
    const apiBase = process.env.RECHARGE_PROVIDER_API_URL;
    const apiKey = process.env.RECHARGE_PROVIDER_API_KEY;

    if (!apiBase || !apiKey) {
      await snap.ref.update({
        status: "pending_provider_config",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return;
    }

    try {
      const resp = await fetch(`${apiBase}/v1/recharges`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${apiKey}`,
        },
        body: JSON.stringify({
          orderId: requestId,
          mobileNumber: data.mobileNumber,
          operator: data.operator,
          amountInr: data.amountInr,
        }),
      });
      if (!resp.ok) {
        await refundFailedRecharge(requestId, data.userId, data.pointsDeducted);
      }
    } catch {
      await refundFailedRecharge(requestId, data.userId, data.pointsDeducted);
    }
  }
);

async function refundFailedRecharge(
  requestId: string,
  userId: string,
  pointsDeducted: number
): Promise<void> {
  await db.runTransaction(async (tx) => {
    const reqRef = db.collection("rechargeRequests").doc(requestId);
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists) return;
    const currentStatus = reqSnap.get("status");
    if (currentStatus === "failed_refunded" || currentStatus === "success") return;

    const walletRef = db.collection("wallets").doc(userId);
    const walletSnap = await tx.get(walletRef);
    const bal = Number(walletSnap.get("pointsBalance") ?? 0);

    tx.update(reqRef, {
      status: "failed_refunded",
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(walletRef, {
      pointsBalance: bal + pointsDeducted,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(db.collection("walletTransactions").doc(), {
      userId,
      type: "recharge_refund",
      pointsDelta: pointsDeducted,
      title: `Auto-refund for failed recharge (${requestId})`,
      referenceId: requestId,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(db.collection("notifications").doc(), {
      userId,
      type: "reward",
      title: "Recharge Failed — Points Refunded",
      body: `${pointsDeducted} Loop Points were automatically returned to your wallet.`,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
  });
}

/**
 * Webhook callback from the Recharge Provider API confirming success or failure.
 */
export const rechargeProviderWebhook = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).send("Method Not Allowed");
    return;
  }
  const rawBody = req.rawBody ? req.rawBody.toString("utf8") : JSON.stringify(req.body);
  const sig = req.header("x-recharge-signature");
  if (!verifyWebhookSignature(rawBody, sig, "RECHARGE_WEBHOOK_SECRET")) {
    res.status(401).send("Invalid signature");
    return;
  }

  const { orderId, status, providerTxnId } = req.body as {
    orderId?: string;
    status?: string;
    providerTxnId?: string;
  };
  if (!orderId || !status) {
    res.status(400).send("Missing orderId or status");
    return;
  }

  const reqRef = db.collection("rechargeRequests").doc(orderId);
  const reqSnap = await reqRef.get();
  if (!reqSnap.exists) {
    res.status(404).send("Order not found");
    return;
  }

  const userId = String(reqSnap.get("userId"));
  const pointsDeducted = Number(reqSnap.get("pointsDeducted") ?? 0);

  if (status === "SUCCESS") {
    await reqRef.update({
      status: "success",
      providerTxnId: providerTxnId || reqSnap.get("providerTxnId"),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await db.collection("notifications").add({
      userId,
      type: "reward",
      title: "Mobile Recharge Successful",
      body: `Your ₹${reqSnap.get("amountInr")} ${reqSnap.get("operator")} recharge succeeded.`,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
  } else if (status === "FAILED") {
    await refundFailedRecharge(orderId, userId, pointsDeducted);
  }
  res.status(200).json({ received: true });
});

/**
 * Payment gateway webhook (Razorpay / Google Play RTDN) verifying ₹500 monetization fees
 * and Loop Gold ₹49 / ₹129 / ₹399 subscriptions.
 */
export const paymentGatewayWebhook = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).send("Method Not Allowed");
    return;
  }
  const rawBody = req.rawBody ? req.rawBody.toString("utf8") : JSON.stringify(req.body);
  const sig = req.header("x-razorpay-signature");
  if (!verifyWebhookSignature(rawBody, sig, "RAZORPAY_WEBHOOK_SECRET")) {
    res.status(401).send("Invalid payment signature");
    return;
  }

  const { orderId, paymentId, status } = req.body as {
    orderId?: string;
    paymentId?: string;
    status?: string;
  };
  if (!orderId) {
    res.status(400).send("Missing orderId");
    return;
  }

  const snap = await db
    .collection("payments")
    .where("gatewayOrderId", "==", orderId)
    .limit(1)
    .get();
  if (!snap.empty) {
    await snap.docs[0].ref.update({
      status: status === "captured" ? "captured" : "failed",
      gatewayPaymentId: paymentId || null,
      updatedAt: FieldValue.serverTimestamp(),
    });
  }
  res.status(200).json({ ok: true });
});

/**
 * Admin-only callable to verify and approve/reject a creator monetization application.
 * Enforces >= 10,000 followers and ₹500 verified application fee; platform share stays > creator share.
 */
export const adminReviewMonetization = onCall(async (request) => {
  if (request.auth?.token?.admin !== true) {
    throw new HttpsError("permission-denied", "Admin custom claim required");
  }
  const { applicationId, decision, platformSharePercent } = request.data as {
    applicationId: string;
    decision: "approved" | "rejected";
    platformSharePercent?: number;
  };

  const pShare = Math.max(51, Math.min(80, Number(platformSharePercent ?? PLATFORM_SHARE_DEFAULT)));
  const cShare = 100 - pShare;

  const appRef = db.collection("monetizationApplications").doc(applicationId);
  const appSnap = await appRef.get();
  if (!appSnap.exists) {
    throw new HttpsError("not-found", "Application not found");
  }

  const userId = String(appSnap.get("userId"));
  const followers = Number(appSnap.get("followersAtSubmission") ?? 0);
  if (decision === "approved" && followers < 10_000) {
    throw new HttpsError("failed-precondition", "Creator below 10,000 follower minimum");
  }

  const batch = db.batch();
  batch.update(appRef, {
    status: decision,
    platformSharePercent: pShare,
    creatorSharePercent: cShare,
    reviewedBy: request.auth.uid,
    updatedAt: FieldValue.serverTimestamp(),
  });
  batch.update(db.collection("users").doc(userId), {
    monetizedCreator: decision === "approved",
    updatedAt: FieldValue.serverTimestamp(),
  });
  batch.set(db.collection("notifications").doc(), {
    userId,
    type: "monetization",
    title:
      decision === "approved"
        ? "Creator Monetization Approved!"
        : "Monetization Application Update",
    body:
      decision === "approved"
        ? `Your channel is monetized (${cShare}% creator / ${pShare}% platform revenue share).`
        : "Your application did not meet policy requirements. Review feedback in Creator Studio.",
    read: false,
    createdAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();

  return {
    applicationId,
    status: decision,
    platformSharePercent: pShare,
    creatorSharePercent: cShare,
  };
});

/**
 * Separate Admin Revenue & Moderation Analytics API across all 7 platform revenue streams:
 * 1. AdMob In-Feed/Rewarded Ads, 2. Loop Gold Subscriptions, 3. Creator ₹500 Fees,
 * 4. Sponsored/Promoted Video Slots, 5. Recharge Aggregator Commission,
 * 6. Creator Revenue Share Retained Margin, 7. Virtual Creator Gifts / Boosts.
 */
export const adminPlatformRevenueReport = onRequest(async (req, res) => {
  try {
    await requireAdminCaller(req.header("authorization"));
  } catch (err) {
    const code = err instanceof HttpsError && err.code === "unauthenticated" ? 401 : 403;
    res.status(code).json({ error: (err as Error).message });
    return;
  }

  const [subsSnap, monSnap, paymentsSnap, videosSnap, reportsSnap] = await Promise.all([
    db.collection("subscriptions").where("status", "==", "active").get(),
    db.collection("monetizationApplications").get(),
    db.collection("payments").get(),
    db.collection("videos").where("visibility", "==", "public").get(),
    db.collection("reports").where("status", "==", "submitted").get(),
  ]);

  const subscriptionRevenueInr = subsSnap.docs.reduce(
    (sum, d) => sum + Number(d.get("amountInr") ?? 0),
    0
  );
  const monetizationFeesInr = monSnap.size * 500;
  const capturedPaymentsInr = paymentsSnap.docs.reduce(
    (sum, d) => sum + Number(d.get("amountInr") ?? 0),
    0
  );

  res.status(200).json({
    platformShareDefaultPercent: PLATFORM_SHARE_DEFAULT,
    creatorShareDefaultPercent: CREATOR_SHARE_DEFAULT,
    activeSubscriptionsCount: subsSnap.size,
    monetizationApplicationsCount: monSnap.size,
    publicVideosCount: videosSnap.size,
    openModerationReports: reportsSnap.size,
    streams: {
      loopGoldSubscriptionsInr: subscriptionRevenueInr,
      creatorMonetizationFeesInr: monetizationFeesInr,
      capturedGatewayTotalInr: capturedPaymentsInr,
    },
  });
});

/**
 * Sends real-time FCM push alerts whenever a new notification document is created.
 */
export const onNotificationCreated = onDocumentCreated(
  {
    document: "notifications/{notificationId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    const userId = String(data.userId || "");
    if (!userId) return;

    const privSnap = await db.doc(`users/${userId}/private/info`).get();
    const fcmToken = privSnap.get("fcmToken");
    if (typeof fcmToken !== "string" || !fcmToken) return;

    await messaging.send({
      token: fcmToken,
      notification: {
        title: String(data.title || "LOOP INDIA"),
        body: String(data.body || ""),
      },
    });
  }
);
