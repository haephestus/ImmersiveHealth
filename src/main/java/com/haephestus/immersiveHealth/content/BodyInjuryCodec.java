package com.haephestus.immersiveHealth.content;

import java.util.ArrayList;
import java.util.List;

import com.haephestus.immersiveHealth.capabilities.Dressing;
import com.haephestus.immersiveHealth.sim.BodyInjurySnapshot;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Wire format for {@link BodyInjurySnapshot}.
 *
 * <p>Same rationale as {@link BloodPanelCodec}: the value object stays pure (D-023), so the
 * conversion to a buffer lives here, in the content layer, which is allowed to know about the
 * network. Written field-by-field, not as a raw NBT blob, so a field added on one end is a
 * compile error on the other rather than a silent truncation.
 *
 * <p>The region count is written rather than assumed, so a client on a build with a different
 * {@code BodyRegion} arity fails loudly at read time instead of reading past the end.
 */
public final class BodyInjuryCodec {

    private BodyInjuryCodec() {}

    public static void write(FriendlyByteBuf buf, BodyInjurySnapshot snapshot) {
        buf.writeFloat(snapshot.adrenaline());
        buf.writeFloat(snapshot.shock());
        buf.writeFloat(snapshot.bloodLoss());
        buf.writeFloat(snapshot.coreTemp());
        buf.writeVarInt(snapshot.count());
        for (int i = 0; i < snapshot.count(); i++) {
            BodyInjurySnapshot.Limb limb = snapshot.limb(i);
            buf.writeFloat(limb.health());
            buf.writeFloat(limb.maxHealth());
            buf.writeFloat(limb.bleeding());
            buf.writeUtf(limb.dressing().name());
            buf.writeBoolean(limb.fractured());
            buf.writeBoolean(limb.splinted());
            buf.writeFloat(limb.cold());
            buf.writeFloat(limb.infection());
            buf.writeFloat(limb.boneHealth());
            buf.writeFloat(limb.boneMaxHealth());
            buf.writeVarInt(limb.wounds().size());
            for (String wound : limb.wounds()) {
                buf.writeUtf(wound);
            }
        }
    }

    public static BodyInjurySnapshot read(FriendlyByteBuf buf) {
        float adrenaline = buf.readFloat();
        float shock = buf.readFloat();
        float bloodLoss = buf.readFloat();
        float coreTemp = buf.readFloat();
        int count = buf.readVarInt();
        BodyInjurySnapshot.Limb[] limbs = new BodyInjurySnapshot.Limb[count];
        for (int i = 0; i < count; i++) {
            float health = buf.readFloat();
            float maxHealth = buf.readFloat();
            float bleeding = buf.readFloat();
            Dressing dressing = Dressing.byName(buf.readUtf());
            if (dressing == null) {
                dressing = Dressing.NONE;
            }
            boolean fractured = buf.readBoolean();
            boolean splinted = buf.readBoolean();
            float cold = buf.readFloat();
            float infection = buf.readFloat();
            float boneHealth = buf.readFloat();
            float boneMaxHealth = buf.readFloat();
            int woundCount = buf.readVarInt();
            List<String> wounds = new ArrayList<>(woundCount);
            for (int j = 0; j < woundCount; j++) {
                wounds.add(buf.readUtf());
            }
            limbs[i] = new BodyInjurySnapshot.Limb(health, maxHealth, bleeding, dressing,
                    fractured, splinted, List.copyOf(wounds), cold, infection,
                    boneHealth, boneMaxHealth);
        }
        return BodyInjurySnapshot.of(limbs, adrenaline, shock, bloodLoss, coreTemp);
    }
}
