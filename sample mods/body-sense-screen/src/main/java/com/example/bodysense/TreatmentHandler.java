package com.example.bodysense;

/**
 * The bridge to your real gameplay. Implement this against your inventory and injury system.
 *
 * On a dedicated server, apply() and examine() should send a packet to the server and let the
 * server decide the outcome. The screen only reports what the player chose. It never says whether
 * the choice was right.
 */
public interface TreatmentHandler {

    /** How many of this item the player is carrying. Shown on the button. */
    int count(Treatment treatment);

    /** The player applied a treatment to a limb. Consume the item and update the injury. */
    void apply(Limb limb, Treatment treatment);

    /** The player pressed on a limb. If it hurts, this is where you apply the cost. */
    void examine(Limb limb, boolean hurts);
}
