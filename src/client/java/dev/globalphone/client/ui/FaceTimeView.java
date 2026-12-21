package dev.globalphone.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class FaceTimeView extends RecentsView {
   FaceTimeView(PhoneOS os) {
      super(os, true);
   }
}
