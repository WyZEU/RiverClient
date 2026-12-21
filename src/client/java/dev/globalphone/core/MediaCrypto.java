package dev.globalphone.core;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Photos and voice messages are encrypted with a key of their own before they leave. The key
 * travels inside the sealed message, so River only ever holds bytes it cannot read.
 */
public final class MediaCrypto {
   private static final SecureRandom RANDOM = new SecureRandom();

   private MediaCrypto() {
   }

   /** Everything base64, ready for JSON. */
   public record Sealed(String data, String key, String iv) {
   }

   public static Sealed seal(byte[] plain) {
      byte[] key = new byte[32];
      byte[] iv = new byte[12];
      RANDOM.nextBytes(key);
      RANDOM.nextBytes(iv);

      try {
         Base64.Encoder b64 = Base64.getEncoder();
         return new Sealed(b64.encodeToString(run(Cipher.ENCRYPT_MODE, plain, key, iv)), b64.encodeToString(key), b64.encodeToString(iv));
      } catch (GeneralSecurityException error) {
         throw new IllegalStateException(error);
      }
   }

   /** Throws if the bytes are not the ones that were sealed. */
   public static byte[] open(String data, String key, String iv) throws GeneralSecurityException {
      Base64.Decoder b64 = Base64.getDecoder();
      return run(Cipher.DECRYPT_MODE, b64.decode(data), b64.decode(key), b64.decode(iv));
   }

   private static byte[] run(int mode, byte[] data, byte[] key, byte[] iv) throws GeneralSecurityException {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
      return cipher.doFinal(data);
   }
}
