package dev.wyz.clientcore.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * End-to-end encryption for River friend messages and calls. The launcher has the same
 * scheme in river-e2e.js; the two must stay in step.
 *
 * Each PC keeps one X25519 key per account, shared by the game and the launcher. Its public
 * half is signed by the player's Mojang certificate, and whoever uses it checks that Mojang
 * signature themselves, so River's server cannot hand out a key of its own.
 *
 * Every call here may use the network and must stay off the client thread.
 */
public final class RiverE2E {
    /** A blocking River call; null when River could not be reached. */
    public interface Api {
        JsonObject call(String route, JsonObject body);
    }

    private static final Base64.Encoder B64 = Base64.getEncoder();
    private static final Base64.Decoder UNB64 = Base64.getDecoder();
    private static final byte[] SPKI_PREFIX = {0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x6e, 0x03, 0x21, 0x00};
    private static final long FRESH_MS = 60_000L;
    public static final String UNREADABLE = "Can't read this message on this PC.";

    private final Path dir;
    private final String self;
    private final Api api;
    private final Supplier<List<byte[]>> mojangKeys;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> fetchedAt = new HashMap<>();
    /** Who has had a key, readable from the screen without waiting on the network. */
    private final java.util.Set<String> pinned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private List<byte[]> mojang;
    private JsonObject pins;
    private String device;
    private PrivateKey devicePrivate;

    public RiverE2E(Path dir, String uuid, Api api, Supplier<List<byte[]>> mojangKeys) {
        this.dir = dir;
        this.self = plain(uuid);
        this.api = api;
        this.mojangKeys = mojangKeys;
        pinned.addAll(pins().keySet());
    }

    public static String plain(String uuid) {
        return uuid == null ? "" : uuid.replace("-", "").toLowerCase(java.util.Locale.ROOT);
    }

    // ------------------------------------------------------------------ this PC's key

    public synchronized String device() throws GeneralSecurityException, IOException {
        if (device != null) return device;
        Path file = dir.resolve(self + ".json");
        if (!Files.exists(file)) {
            KeyPair pair = KeyPairGenerator.getInstance("X25519").generateKeyPair();
            byte[] spki = pair.getPublic().getEncoded();
            JsonObject json = new JsonObject();
            json.addProperty("v", 1);
            json.addProperty("private", B64.encodeToString(pair.getPrivate().getEncoded()));
            json.addProperty("public", B64.encodeToString(Arrays.copyOfRange(spki, spki.length - 32, spki.length)));
            Files.createDirectories(dir);
            try {
                // CREATE_NEW: if the launcher made one first, that one is used.
                Files.writeString(file, json.toString(), StandardOpenOption.CREATE_NEW);
            } catch (FileAlreadyExistsException ignored) {
            }
        }
        JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        devicePrivate = KeyFactory.getInstance("X25519").generatePrivate(new PKCS8EncodedKeySpec(UNB64.decode(json.get("private").getAsString())));
        device = json.get("public").getAsString();
        return device;
    }

    /** Signs this PC's key with the player's Mojang certificate and hands it to River. */
    public boolean publish(String certPublicKey, PrivateKey certPrivate, String certSignature, String expiresAt)
            throws GeneralSecurityException, IOException {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(certPrivate);
        signer.update(attestation(self, device()));
        JsonObject entry = new JsonObject();
        entry.addProperty("device", device());
        entry.addProperty("cert", certPublicKey);
        entry.addProperty("certSig", certSignature);
        entry.addProperty("expiresAt", expiresAt);
        entry.addProperty("sig", B64.encodeToString(signer.sign()));
        JsonObject reply = api.call("/keys/publish", entry);
        return reply != null && reply.has("ok") && reply.get("ok").getAsBoolean();
    }

    private static byte[] attestation(String uuid, String device) {
        return ("river-e2e-v1\n" + uuid + "\n" + device).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Mojang signed the certificate (so it is this account's), and the certificate signed the
     * device key. An expired certificate still proves that, so expiry is not checked.
     */
    boolean verify(String uuid, JsonObject entry) {
        try {
            if (!mojangKnown()) return false;
            byte[] cert = UNB64.decode(entry.get("cert").getAsString());
            ByteBuffer signed = ByteBuffer.allocate(24 + cert.length);
            signed.putLong(Long.parseUnsignedLong(uuid.substring(0, 16), 16));
            signed.putLong(Long.parseUnsignedLong(uuid.substring(16), 16));
            signed.putLong(Instant.parse(entry.get("expiresAt").getAsString()).toEpochMilli());
            signed.put(cert);
            byte[] certSignature = UNB64.decode(entry.get("certSig").getAsString());
            boolean byMojang = false;
            for (byte[] key : mojang) {
                Signature check = Signature.getInstance("SHA1withRSA");
                check.initVerify(rsa(key));
                check.update(signed.array());
                if (check.verify(certSignature)) {
                    byMojang = true;
                    break;
                }
            }
            if (!byMojang) return false;
            Signature check = Signature.getInstance("SHA256withRSA");
            check.initVerify(rsa(cert));
            check.update(attestation(uuid, entry.get("device").getAsString()));
            return check.verify(UNB64.decode(entry.get("sig").getAsString()));
        } catch (Exception e) {
            return false;
        }
    }

    private static PublicKey rsa(byte[] der) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    // ------------------------------------------------------------------ other people's keys

    private JsonObject pins() {
        if (pins == null) {
            try {
                pins = JsonParser.parseString(Files.readString(dir.resolve("peers-" + self + ".json"))).getAsJsonObject();
            } catch (Exception e) {
                pins = new JsonObject();
            }
        }
        return pins;
    }

    /**
     * The device keys of a player. Once someone has had a key it is remembered, so River
     * cannot make a later message go out unencrypted by saying they have none.
     */
    public synchronized List<String> keysFor(String uuid, boolean refresh) {
        uuid = plain(uuid);
        Long at = fetchedAt.get(uuid);
        if (refresh || at == null || System.currentTimeMillis() - at > FRESH_MS) {
            JsonObject body = new JsonObject();
            body.addProperty("uuid", uuid);
            JsonObject reply = api.call("/keys/get", body);
            if (reply != null && reply.has("keys") && (reply.getAsJsonArray("keys").isEmpty() || mojangKnown())) {
                fetchedAt.put(uuid, System.currentTimeMillis());
                JsonArray verified = new JsonArray();
                for (JsonElement element : reply.getAsJsonArray("keys")) {
                    if (element.isJsonObject() && verify(uuid, element.getAsJsonObject())) {
                        verified.add(element.getAsJsonObject().get("device").getAsString());
                    }
                }
                if (!verified.isEmpty()) pin(uuid, verified);
            }
        }
        List<String> keys = new ArrayList<>();
        if (pins().has(uuid)) pins().getAsJsonObject(uuid).getAsJsonArray("keys").forEach(k -> keys.add(k.getAsString()));
        return keys;
    }

    private boolean mojangKnown() {
        if (mojang == null) {
            List<byte[]> keys = mojangKeys.get();
            if (keys == null || keys.isEmpty()) return false;
            mojang = keys;
        }
        return true;
    }

    private void pin(String uuid, JsonArray keys) {
        JsonObject old = pins().has(uuid) ? pins().getAsJsonObject(uuid) : null;
        if (old != null && old.getAsJsonArray("keys").equals(keys)) return;
        JsonObject entry = new JsonObject();
        entry.addProperty("since", old != null ? old.get("since").getAsLong() : System.currentTimeMillis());
        entry.add("keys", keys);
        pins().add(uuid, entry);
        pinned.add(uuid);
        try {
            Files.createDirectories(dir);
            Path temp = dir.resolve("peers-" + self + ".json.tmp");
            Files.writeString(temp, pins().toString());
            Files.move(temp, dir.resolve("peers-" + self + ".json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        }
    }

    /** Whether messages to this player are sealed. Safe on the client thread. */
    public boolean sealsTo(String uuid) {
        return pinned.contains(plain(uuid));
    }

    /** When this player was first seen with a key; 0 if never. */
    public synchronized long pinnedSince(String uuid) {
        uuid = plain(uuid);
        return pins().has(uuid) ? pins().getAsJsonObject(uuid).get("since").getAsLong() : 0L;
    }

    // ------------------------------------------------------------------ messages

    /** The sealed form of a message to [peer], or null if they have no key to seal it to. */
    public synchronized String seal(String peer, String text) throws GeneralSecurityException, IOException {
        peer = plain(peer);
        List<String> theirs = keysFor(peer, false);
        if (theirs.isEmpty()) {
            // No answer is not the same as no key: never fall back to plain on a failed lookup.
            if (!fetchedAt.containsKey(peer)) throw new IOException("Could not check their encryption key.");
            return null;
        }
        LinkedHashSet<String> recipients = new LinkedHashSet<>(theirs);
        recipients.addAll(keysFor(self, false));
        recipients.add(device());

        KeyPair ephemeral = KeyPairGenerator.getInstance("X25519").generateKeyPair();
        byte[] spki = ephemeral.getPublic().getEncoded();
        byte[] key = new byte[32];
        byte[] iv = new byte[12];
        random.nextBytes(key);
        random.nextBytes(iv);
        byte[] aad = ("river-dm-v1|" + self + "|" + peer).getBytes(StandardCharsets.UTF_8);

        JsonObject wrapped = new JsonObject();
        for (String recipient : recipients) {
            String kid = kid(recipient);
            byte[] secret = concat(agree(ephemeral.getPrivate(), recipient), agree(devicePrivate, recipient));
            byte[] kek = hkdf(secret, "river-dm-v1", kid);
            wrapped.addProperty(kid, B64.encodeToString(gcm(Cipher.ENCRYPT_MODE, kek, new byte[12], aad, key)));
        }
        JsonObject sealed = new JsonObject();
        sealed.addProperty("v", 1);
        sealed.addProperty("s", device());
        sealed.addProperty("e", B64.encodeToString(Arrays.copyOfRange(spki, spki.length - 32, spki.length)));
        sealed.addProperty("iv", B64.encodeToString(iv));
        sealed.addProperty("c", B64.encodeToString(gcm(Cipher.ENCRYPT_MODE, key, iv, aad, text.getBytes(StandardCharsets.UTF_8))));
        sealed.add("k", wrapped);
        return sealed.toString();
    }

    /** The text of a sealed message, or null if this PC cannot read it or cannot trust its sender. */
    public synchronized String open(String sealed, String from, String to) {
        try {
            from = plain(from);
            JsonObject json = JsonParser.parseString(sealed).getAsJsonObject();
            byte[] key = contentKey(json, from, to);
            if (key == null) return null;
            byte[] text = gcm(Cipher.DECRYPT_MODE, key, UNB64.decode(json.get("iv").getAsString()), aad(from, to), UNB64.decode(json.get("c").getAsString()));
            return new String(text, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The key of this one message, for a report: it opens the message it came from and no
     * other. Null if this PC cannot read the message.
     */
    public synchronized String messageKey(String sealed, String from, String to) {
        try {
            byte[] key = contentKey(JsonParser.parseString(sealed).getAsJsonObject(), plain(from), to);
            return key == null ? null : B64.encodeToString(key);
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] aad(String from, String to) {
        return ("river-dm-v1|" + from + "|" + plain(to)).getBytes(StandardCharsets.UTF_8);
    }

    private byte[] contentKey(JsonObject json, String from, String to) throws GeneralSecurityException, IOException {
        String sender = json.get("s").getAsString();
        if (!known(from, sender)) return null;
        JsonElement mine = json.getAsJsonObject("k").get(kid(device()));
        if (mine == null) return null;
        byte[] secret = concat(agree(devicePrivate, json.get("e").getAsString()), agree(devicePrivate, sender));
        byte[] kek = hkdf(secret, "river-dm-v1", kid(device()));
        return gcm(Cipher.DECRYPT_MODE, kek, new byte[12], aad(from, to), UNB64.decode(mine.getAsString()));
    }

    /**
     * A message from River with its text, and any attachment, made readable. A plain message
     * from someone who already had a key is marked, since River could have written it.
     */
    public JsonObject reveal(JsonObject message) {
        if (message == null || !message.has("from") || !message.has("text")) return message;
        if (message.has("deleted") && message.get("deleted").getAsBoolean()) return message;
        String from = plain(message.get("from").getAsString());
        String to = message.has("to") ? message.get("to").getAsString() : "";
        if (message.has("e2e")) {
            String text = open(message.get("e2e").getAsString(), from, to);
            JsonObject shown = message.deepCopy();
            shown.remove("e2e");
            shown.remove("extra");
            shown.addProperty("text", text != null ? text : UNREADABLE);
            shown.addProperty("encrypted", text != null);
            if (text != null && message.has("extra")) {
                try {
                    shown.add("attach", JsonParser.parseString(open(message.get("extra").getAsString(), from, to)));
                } catch (Exception ignored) {
                    // Only the attachment is lost; the text still says what was sent.
                }
            }
            return shown;
        }
        long since = pinnedSince(from);
        if (since > 0 && !from.equals(self) && message.has("at") && message.get("at").getAsLong() > since) {
            JsonObject shown = message.deepCopy();
            shown.addProperty("text", "(not encrypted) " + message.get("text").getAsString());
            shown.addProperty("encrypted", false);
            return shown;
        }
        return message;
    }

    private boolean known(String uuid, String key) throws GeneralSecurityException, IOException {
        if (uuid.equals(self) && key.equals(device())) return true;
        return keysFor(uuid, false).contains(key) || keysFor(uuid, true).contains(key);
    }

    // ------------------------------------------------------------------ calls

    /*
      WebRTC already encrypts the audio and video between the two games, keyed by the
      certificate fingerprint in each side's offer or answer. River passes those along, so
      each side tags them with a key only the two players share: a swapped fingerprint,
      which is how a server would listen in, fails the check.
    */

    /** Proof to send with an offer or answer, or null if [peer] has no key. */
    public synchronized JsonObject callProof(String peer, String callId, String type, String sdp)
            throws GeneralSecurityException, IOException {
        List<String> theirs = keysFor(peer, true);
        if (theirs.isEmpty()) return null;
        JsonObject tags = new JsonObject();
        for (String key : theirs) tags.addProperty(kid(key), tag(key, callId, self, type, sdp));
        JsonObject proof = new JsonObject();
        proof.addProperty("s", device());
        proof.add("m", tags);
        return proof;
    }

    /** Whether an offer or answer really came from [peer] unchanged. */
    public synchronized boolean checkCall(String peer, String callId, String type, String sdp, JsonObject proof) {
        try {
            peer = plain(peer);
            String sender = proof.get("s").getAsString();
            if (!known(peer, sender)) return false;
            String expected = tag(sender, callId, peer, type, sdp);
            JsonElement given = proof.getAsJsonObject("m").get(kid(device()));
            return given != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), given.getAsString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    private String tag(String other, String callId, String from, String type, String sdp) throws GeneralSecurityException, IOException {
        device();
        List<String> prints = new ArrayList<>();
        for (String line : sdp.split("\n")) if (line.startsWith("a=fingerprint:")) prints.add(line.trim());
        if (prints.isEmpty()) throw new GeneralSecurityException("no fingerprint");
        byte[] key = hkdf(agree(devicePrivate, other), "river-call-v1", "");
        return B64.encodeToString(hmac(key, ("river-call-v1|" + callId + "|" + from + "|" + type + "|" + String.join(",", prints)).getBytes(StandardCharsets.UTF_8)));
    }

    // ------------------------------------------------------------------ primitives

    static String kid(String device) throws GeneralSecurityException {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(UNB64.decode(device));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 8; i++) out.append(String.format("%02x", hash[i]));
        return out.toString();
    }

    private static byte[] agree(PrivateKey mine, String theirs) throws GeneralSecurityException {
        byte[] spki = concat(SPKI_PREFIX, UNB64.decode(theirs));
        KeyAgreement agreement = KeyAgreement.getInstance("X25519");
        agreement.init(mine);
        agreement.doPhase(KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(spki)), true);
        return agreement.generateSecret();
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    /** HKDF-SHA256 for one 32-byte block. */
    private static byte[] hkdf(byte[] secret, String salt, String info) throws GeneralSecurityException {
        byte[] prk = hmac(salt.getBytes(StandardCharsets.UTF_8), secret);
        return hmac(prk, concat(info.getBytes(StandardCharsets.UTF_8), new byte[]{1}));
    }

    private static byte[] gcm(int mode, byte[] key, byte[] iv, byte[] aad, byte[] data) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(aad);
        return cipher.doFinal(data);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
