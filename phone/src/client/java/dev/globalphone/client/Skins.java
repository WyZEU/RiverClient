package dev.globalphone.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

@Environment(EnvType.CLIENT)
public final class Skins {
   private static final Map<UUID, GameProfile> profiles = new ConcurrentHashMap<>();
   private static final Map<UUID, Boolean> requested = new ConcurrentHashMap<>();
   private static final ExecutorService fetcher = Executors.newFixedThreadPool(2, r -> {
      Thread t = new Thread(r, "GlobalPhone-Skins");
      t.setDaemon(true);
      return t;
   });

   private Skins() {
   }

   public static PlayerSkin get(String uuid) {
      UUID id;
      try {
         id = UUID.fromString(uuid);
      } catch (Exception var4) {
         return DefaultPlayerSkin.get(new UUID(0L, 0L));
      }

      Minecraft mc = Minecraft.getInstance();
      GameProfile p = profiles.get(id);
      if (p == null) {
         if (requested.putIfAbsent(id, Boolean.TRUE) == null) {
            CompletableFuture.runAsync(() -> {
               try {
                  ProfileResult r = mc.services().sessionService().fetchProfile(id, false);
                  if (r != null) {
                     profiles.put(id, r.profile());
                  }
               } catch (Exception var3x) {
               }
            }, fetcher);
         }

         return DefaultPlayerSkin.get(id);
      } else {
         return mc.getSkinManager().createLookup(p, false).get();
      }
   }
}
