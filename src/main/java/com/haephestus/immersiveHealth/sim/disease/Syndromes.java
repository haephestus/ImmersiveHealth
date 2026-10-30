package com.haephestus.immersiveHealth.sim.disease;

import java.util.List;

/**
 * The first-party syndrome keys: every presentation the shipped model knows, named as a constant.
 *
 * <p><b>The definitions are data, not this file.</b> Each key names a JSON file under
 * {@code data/immersivehealth/syndromes/} whose contents are loaded by {@link SyndromeData} into a
 * {@link SyndromeRegistry}. This class holds only the ids so that first-party disease classes read
 * as {@code sink.add(Syndromes.ANAEMIA, ...)} rather than a string literal, and so the built-in
 * loader knows which files to expect. A pack adds a syndrome by dropping a file in that folder —
 * no edit here, no recompile, and the constant set is not the ceiling.
 *
 * <p><b>Which effects are honest proxies.</b> Vanilla has no fever, no cough, no pallor and no
 * bleeding as effects. Where a presentation cannot be honestly proxied it is defined with no
 * tiers (a tracked, silent syndrome) rather than borrowing an effect that misrepresents it — the
 * same judgement {@code NutritionSyndromes} recorded before this package existed. Concretely:
 * <ul>
 *   <li>slowed motion stands in for anaemia and metabolic depression, as before;</li>
 *   <li>{@code mining_fatigue} stands in for respiratory illness and local inflammation (a body
 *       that works slowly and tires);</li>
 *   <li>{@code poison} stands in for the toxaemia of early sepsis;</li>
 *   <li>{@code confusion} stands in for the nausea of gastrointestinal illness.</li>
 * </ul>
 * The exact ladders live in the JSON, where a pack can tune them.
 */
public final class Syndromes {

    // --- syndrome keys ---

    /** Soreness and impaired use confined to the site of a wound. */
    public static final Syndrome LOCAL_INFLAMMATION = new Syndrome("immersivehealth:local_inflammation");
    /** A whole-body inflammatory response: malaise, weakness. */
    public static final Syndrome SYSTEMIC_INFLAMMATION = new Syndrome("immersivehealth:systemic_inflammation");
    /** Systemic inflammation past the point of compensation. */
    public static final Syndrome SEPSIS = new Syndrome("immersivehealth:sepsis");
    /** Cough, breathlessness and the fatigue of a respiratory infection. */
    public static final Syndrome RESPIRATORY = new Syndrome("immersivehealth:respiratory");
    /** Tissue hypoxia from too little oxygen-carrying blood. */
    public static final Syndrome ANAEMIA = new Syndrome("immersivehealth:anaemia");
    /** The body running its metabolism down: fatigue before breakdown. */
    public static final Syndrome METABOLIC_DEPRESSION = new Syndrome("immersivehealth:metabolic_depression");
    /** Weakness from exhausted mineral salts or a wasting body. */
    public static final Syndrome WEAKNESS = new Syndrome("immersivehealth:weakness");
    /** Nerve involvement with no honest vanilla effect; tracked, currently silent. */
    public static final Syndrome NEUROLOGICAL = new Syndrome("immersivehealth:neurological");
    /** Nausea, poor appetite and gut disturbance. */
    public static final Syndrome GASTROINTESTINAL = new Syndrome("immersivehealth:gastrointestinal");
    /** Blood loss, external or internal. */
    public static final Syndrome HAEMORRHAGIC = new Syndrome("immersivehealth:haemorrhagic");
    /** A mechanical defect of bone, joint or muscle. */
    public static final Syndrome MUSCULOSKELETAL = new Syndrome("immersivehealth:musculoskeletal");
    /** Hormonal disturbance, classically the thyroid/iodine axis. */
    public static final Syndrome ENDOCRINE = new Syndrome("immersivehealth:endocrine");
    /** Skin and wound-healing failure. */
    public static final Syndrome DERMATOLOGICAL = new Syndrome("immersivehealth:dermatological");

    /** Every first-party syndrome key, in a stable order. */
    public static final List<Syndrome> ALL = List.of(
            LOCAL_INFLAMMATION,
            SYSTEMIC_INFLAMMATION,
            SEPSIS,
            RESPIRATORY,
            ANAEMIA,
            METABOLIC_DEPRESSION,
            WEAKNESS,
            NEUROLOGICAL,
            GASTROINTESTINAL,
            HAEMORRHAGIC,
            MUSCULOSKELETAL,
            ENDOCRINE,
            DERMATOLOGICAL);

    // --- felt-symptom buckets ----------------------------------------------------------------
    //
    // The three icons of the disease board and the symptom HUD: which presentations read as a
    // fever, as pain and as fatigue. The board asks "would this disease feel X" (a profile's
    // presentations); the HUD asks "is this body feeling X now" (a live severity map). Both
    // consult these same buckets — see FeltSymptoms and the board's presentsFever & friends —
    // so a syndrome moving buckets changes every surface that reads them at once.

    /** Fever reads from the systemic-inflammatory and septic presentations. */
    public static final List<Syndrome> FEVER = List.of(SYSTEMIC_INFLAMMATION, SEPSIS);

    /** Pain reads from the musculoskeletal and haemorrhagic presentations. */
    public static final List<Syndrome> PAIN = List.of(MUSCULOSKELETAL, HAEMORRHAGIC);

    /** Fatigue reads from the respiratory, anaemic, weakness and metabolic presentations. */
    public static final List<Syndrome> FATIGUE = List.of(
            RESPIRATORY, ANAEMIA, WEAKNESS, METABOLIC_DEPRESSION);

    private Syndromes() {}
}
