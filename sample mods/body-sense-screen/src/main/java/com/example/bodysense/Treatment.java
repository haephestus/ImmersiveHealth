package com.example.bodysense;

/**
 * The five treatments. All five are always shown. Hiding the irrelevant ones would give away
 * the diagnosis, so a wrong choice should simply waste the item.
 */
public enum Treatment {
    CLOTTING("Clotting", "You pack clotting gauze against"),
    SPLINT("Splint", "You bind a splint to"),
    DISINFECT("Disinfect", "You pour disinfectant over"),
    BANDAGE("Bandage", "You wrap a bandage around"),
    TOURNIQUET("Tourniquet", "You cinch a tourniquet on");

    public final String label;
    public final String verb;

    Treatment(String label, String verb) {
        this.label = label;
        this.verb = verb;
    }
}
