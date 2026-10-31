package com.haephestus.immersiveHealth.sim;

/**
 * The body-water model: two compartments (vascular and tissue) and a separate solute scalar
 * (D-051).
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — every rate arrives as
 * an argument, so the whole model unit-tests in milliseconds. Same contract as {@link Starvation}
 * and {@link Hydration}, and for the same reason.
 *
 * <h2>Why two compartments and a solute</h2>
 * D-050 gave the body one reservoir plus a fast pool, which cannot distinguish a patient who has
 * <em>lost fluid</em> (haemorrhage, diarrhoea) from one who has <em>lost water</em> (sweat, fever).
 * The two are treated differently by the body and must be treated differently by the game, so the
 * state is split:
 *
 * <ul>
 *   <li><b>vascular</b> — the intravascular space. Losing it is losing circulating volume, which is
 *       shock; it is what a wound bleeds out of, and what the body defends first.</li>
 *   <li><b>tissue</b> — interstitial + intracellular water. The reservoir; it is what gets drained
 *       to keep the vascular space full, and what empties in dehydration.</li>
 *   <li><b>solute</b> — the osmotic load, tracked separately from water so that
 *       {@linkplain #osmolality osmolality} is <em>derived</em> rather than asserted. This is what
 *       lets an isotonic bleed leave concentration untouched while a sweat-heavy day raises it.</li>
 * </ul>
 *
 * <p>The distinction is the whole point and it falls out of one rule: removal that takes water and
 * solute together ({@link #removeIsotonic haemorrhage}, urine) preserves osmolality <em>exactly</em>;
 * removal that takes water alone ({@link #loseWater insensible loss}) concentrates the body; intake
 * that is water alone dilutes it. Volume and concentration are independent axes, and the old single
 * pool could only ever move along one of them.
 *
 * <h2>Shape: a value object, not a capability</h2>
 * The state is an immutable {@link State} record, and every operation is a pure function returning
 * a new value. This follows D-023's precedent for {@code sim} value objects rather than the mutable
 * capability shape of {@link com.haephestus.immersiveHealth.capabilities.Thirst}: the maths is the
 * hard part and it should be reproducible from a seed value, not read back out of a mutated object.
 * The capability migration, when it comes, stores three doubles and calls these functions.
 *
 * <h2>What this model deliberately does not know</h2>
 * <ul>
 *   <li><b>Blood vs plasma vs the other named compartments.</b> The reference adult has ~5 L of
 *       blood and ~42 L of total body water; the four names the design uses (ICF, ECF, interstitial,
 *       plasma) are all derivable from these two buckets under fixed fractions. Tracking four would
 *       invent four numbers no mechanic reads; the model tracks two and lets the readout derive the
 *       rest.</li>
 *   <li><b>Anything but water and solute.</b> Sodium, potassium, glucose and protein live in their
 *       own stores (D-031, D-044); this model only exposes the draw so the integration layer can
 *       charge them.</li>
 * </ul>
 */
public final class BodyVolumes {

    // ---- reference adult (70 kg) ------------------------------------------------------------

    /** The intravascular space the body defends. ~5 L of blood. */
    public static final double VASCULAR_SETPOINT = 5.0;

    /**
     * The top of normal for the vascular space. Above this is distension — the hypervolemia signal
     * — not merely "a good drink". Set ~10% above the setpoint, the point at which a fluid bolus
     * stops being free water and starts being a load.
     */
    public static final double VASCULAR_CAPACITY = 5.5;

    /** The tissue reservoir at rest. Interstitial + intracellular. */
    public static final double TISSUE_SETPOINT = 37.0;

    /**
     * The top of normal for the reservoir. Above this the excess is oedema and is excreted rather
     * than stored.
     */
    public static final double TISSUE_CAPACITY = 39.0;

    /** Total body water at rest, ~42 L. */
    public static final double NOMINAL_TOTAL = VASCULAR_SETPOINT + TISSUE_SETPOINT;

    /**
     * The fraction of nominal total water at or above which the transcapillary refill runs at
     * the full configured shift rate. Below it the refill slows linearly with the water the
     * body actually holds ({@link #redistribute}): a hemorrhage that has paid litres out of the
     * tissue reservoir cannot re-arm plasma at full speed, and drinking back the deficit is
     * what restores the full rate. Positioned so that ordinary play — which keeps the body inside a
     * couple litres of nominal between drinks — never leaves the full-rate regime; only the
     * deep-hemorrhage burn (and true dehydration) do.
     */
    public static final double REFILL_FULL_RATE_FRACTION = 0.95;

    /**
     * Solute at rest. Equal to {@link #NOMINAL_TOTAL} by construction, so healthy plasma reads
     * osmolality exactly {@code 1.0}. The absolute unit is arbitrary; only the ratio matters.
     */
    public static final double NOMINAL_SOLUTE = NOMINAL_TOTAL;

    /** The osmolality a healthy body reports. Deviations are read against this. */
    public static final double NOMINAL_OSMOLALITY = 1.0;

    private BodyVolumes() {}

    // ---- state ------------------------------------------------------------------------------

    /**
     * The body's water and solute. Immutable; every operation returns a new one.
     *
     * <p>Volumes are litres of water; solute is in the normalised osmolality unit. Non-negative by
     * construction — a negative compartment is not a state the body can be in, and allowing one
     * would let a buggy caller silently invert osmolality.
     */
    public record State(double vascular, double tissue, double solute) {

        public State {
            if (vascular < 0 || tissue < 0 || solute < 0) {
                throw new IllegalArgumentException(
                        "body compartments cannot be negative: vascular=" + vascular
                                + " tissue=" + tissue + " solute=" + solute);
            }
        }

        /** Total body water, litres. */
        public double total() {
            return vascular + tissue;
        }
    }

    /**
     * The clinical readings, derived from a {@link State}. Nothing here is stored, for the same
     * reason {@link Starvation} derives its phase: a stored copy drifts from the state it copies.
     *
     * @param vascularFraction vascular volume as a share of its setpoint; {@code >1} is full-to-over
     * @param tissueFraction   reservoir volume as a share of its setpoint
     * @param totalFraction    total body water as a share of nominal
     * @param osmolality       {@code solute / total water}; {@code 1.0} healthy, {@code >1}
     *                         concentrated (dehydration), {@code <1} dilute (water load)
     * @param hypovolemia      how far the vascular space is below its setpoint, clamped to [0,1];
     *                         the shock signal, and the one that fires on an acute bleed
     * @param overload         how far the vascular space is above {@link #VASCULAR_CAPACITY};
     *                         0 below normal capacity, rising past it — the hypervolemia signal
     */
    public record Signals(double vascularFraction, double tissueFraction, double totalFraction,
                          double osmolality, double hypovolemia, double overload) {}

    /**
     * The two rates the model needs. Both are per-tick volumes, so "how fast does a bleed
     * compensate" and "how fast does a water load clear" are each one knob.
     *
     * @param shiftRatePerTick   litres exchanged between compartments per tick toward the vascular
     *                           setpoint (transcapillary refill and its reverse). Rate-limited on
     *                           purpose: instantaneous refill would erase the hypovolemia signal
     *                           the same tick a wound caused it, so a bleed would never be an
     *                           emergency.
     * @param diuresisRatePerTick litres of water the kidney can excrete per tick to correct a water
     *                           load (dilute diuresis). Slow on purpose: a drink's dilution is a
     *                           transient error, not an instant one.
     */
    public record Tuning(double shiftRatePerTick, double diuresisRatePerTick) {

        public Tuning {
            if (!(shiftRatePerTick > 0) || !(diuresisRatePerTick > 0)) {
                throw new IllegalArgumentException(
                        "rates must be positive: shift=" + shiftRatePerTick
                                + " diuresis=" + diuresisRatePerTick);
            }
        }

        /**
         * The shipped values. Shift 0.01 L/tick closes a 1 L vascular deficit in ~100 ticks
         * (~5 s at 20 tps) — fast enough that a body recovers from a small wound, slow enough that
         * a large one is a real emergency. Diuresis 0.003 L/tick clears a 1 L water load over
         * ~333 ticks (~17 s), long enough for the relief of a drink to be felt before the kidneys
         * take it back.
         */
        public static Tuning defaults() {
            return new Tuning(0.01, 0.003);
        }
    }

    // ---- constructors -----------------------------------------------------------------------

    /** A healthy body: setpoints, isotonic. */
    public static State nominal() {
        return new State(VASCULAR_SETPOINT, TISSUE_SETPOINT, NOMINAL_SOLUTE);
    }

    // ---- intake and loss --------------------------------------------------------------------

    /**
     * Drinks {@code water} litres carrying {@code solute} osmoles.
     *
     * <p>Intake lands in the <b>vascular</b> space first, not the tissue reservoir — that is what
     * makes a drink immediate relief even though rehydration of the tissues is slower, and it is
     * why a large drink shows as overload before it redistributes. Pure water carries no solute and
     * therefore dilutes; a fluid that carries its own electrolytes preserves osmolality.
     */
    public static State drink(State state, double water, double solute) {
        double w = Math.max(0.0, water);
        double o = Math.max(0.0, solute);
        return new State(state.vascular() + w, state.tissue(), state.solute() + o);
    }

    /**
     * Removes {@code volume} litres of fluid <b>with its solute</b> — haemorrhage, urine, any
     * isotonic loss.
     *
     * <p>The intravascular space is drained first: a wound is in the vascular compartment, so an
     * acute bleed is hypovolemia before it is anything else. Only once the vascular space is
     * exhausted does the loss draw on the tissue reservoir. Because water and solute leave in the
     * body's current ratio, osmolality is preserved <em>exactly</em> — an isotonic bleed is a pure
     * volume problem, and the model keeps it that way.
     *
     * @return the new state, or the same state if {@code volume} is not positive
     */
    public static State removeIsotonic(State state, double volume) {
        double v = Math.max(0.0, volume);
        double total = state.total();
        if (v <= 0.0 || total <= 0.0) return state;
        double fromVascular = Math.min(v, state.vascular());
        double fromTissue = Math.min(v - fromVascular, state.tissue());
        double removed = fromVascular + fromTissue;
        double osm = state.solute() / total;
        return new State(state.vascular() - fromVascular, state.tissue() - fromTissue,
                state.solute() - osm * removed);
    }

    /**
     * Removes {@code volume} litres of <b>water alone</b> — insensible loss, sweat, respiration,
     * the evaporative cost of a fever.
     *
     * <p>No solute leaves with it, so the remaining fluid concentrates and
     * {@linkplain #osmolality osmolality} rises. Drawn from the vascular space first for the same
     * reason as {@link #removeIsotonic}: plasma is what the body filters and evaporates.
     */
    public static State loseWater(State state, double volume) {
        double v = Math.max(0.0, volume);
        if (v <= 0.0) return state;
        double fromVascular = Math.min(v, state.vascular());
        double fromTissue = Math.min(v - fromVascular, state.tissue());
        return new State(state.vascular() - fromVascular, state.tissue() - fromTissue,
                state.solute());
    }

    // ---- homeostasis ------------------------------------------------------------------------

    /**
     * Exchanges fluid between the compartments to bring the vascular space toward its setpoint,
     * at most {@code shiftRatePerTick} litres this tick.
     *
     * <p>Water and solute move together, so the exchange is isotonic and total water and solute are
     * both conserved — internal redistribution changes <em>where</em> the water is, never how much
     * there is or how concentrated. If the vascular space is empty of a deficit the body cannot
     * fill (the tissue has run dry), it simply moves what is available; it never invents water.
     *
     * <p><b>The refill is priced by the body's water status.</b> A body at or above the full-rate
     * fraction of its water refills at the full shift rate — that is the maintained regime the
     * thirst loop keeps everyone inside, and a wound defended there reads as shock first, thirst
     * second. Below it the shift slows linearly with what is left: a body that has paid out liters
     * of interstitial fluid (a deep hemorrhage burn) refills its plasma slowly, and only real
     * volume — drinking, after the bleed is stopped — brings the full-rate refill back. That is
     * the difference between "bandage stops the dying" and "the body actually recovers":
     * resuscitation is a volume you deliver, not a switch you flip. Rate-limited below
     * {@link #REFILL_FULL_RATE_FRACTION}; never above it, so ordinary play is untouched.
     */
    public static State redistribute(State state, Tuning tuning) {
        double gap = VASCULAR_SETPOINT - state.vascular();
        if (gap > 0.0) {
            double afford = Math.min(1.0,
                    state.total() / (NOMINAL_TOTAL * REFILL_FULL_RATE_FRACTION));
            double move = Math.min(gap,
                    Math.min(tuning.shiftRatePerTick() * afford, state.tissue()));
            return new State(state.vascular() + move, state.tissue() - move, state.solute());
        }
        if (gap < 0.0) {
            double room = Math.max(0.0, TISSUE_CAPACITY - state.tissue());
            double move = Math.min(-gap, Math.min(tuning.shiftRatePerTick(), room));
            return new State(state.vascular() - move, state.tissue() + move, state.solute());
        }
        return state;
    }

    /**
     * Dilute diuresis: while the body is over-hydrated (osmolality below normal), the kidney
     * excretes water without solute until osmolality is restored.
     *
     * <p>This is what makes a water load transient rather than permanent, and it is why drinking
     * pure water is not a free way to bank volume: the body will not hold fluid it is too dilute to
     * use. When osmolality is normal or high, the kidney conserves water and this is a no-op — the
     * body does not excrete its way into dehydration.
     */
    public static State correctDilution(State state, Tuning tuning) {
        double total = state.total();
        if (total <= 0.0) return state;
        double osm = state.solute() / total;
        if (osm >= NOMINAL_OSMOLALITY) return state;
        // At nominal osmolality the water that would hold this solute is exactly `solute` litres.
        double excess = total - state.solute();
        if (excess <= 0.0) return state;
        return loseWater(state, Math.min(excess, tuning.diuresisRatePerTick()));
    }

    /**
     * Renal clearance of an isotonic overflow — a load that pushed total body water above the sum
     * of the compartment capacities. Unlike {@link #correctDilution}, this removes water and solute
     * together, because the load it is clearing was isotonic and diluting it away would be wrong.
     */
    public static State clearOverflow(State state, Tuning tuning) {
        double capacity = VASCULAR_CAPACITY + TISSUE_CAPACITY;
        double excess = state.total() - capacity;
        if (excess <= 0.0) return state;
        return removeIsotonic(state, Math.min(excess, tuning.diuresisRatePerTick()));
    }

    /**
     * Advances the body one tick: insensible loss, then redistribution toward the vascular
     * setpoint, then the kidney's corrections.
     *
     * <p>Order matters and matches the physiology. Loss happens first so the deficit the exchange
     * and the signals read is the post-loss one; redistribution runs before the kidney because a
     * healthy body refills its vascular space from tissue before it decides whether anything is
     * truly in excess.
     *
     * @param waterLossPerTick insensible water loss this tick, before any activity multiplier
     */
    public static State tick(State state, double waterLossPerTick, Tuning tuning) {
        State next = loseWater(state, Math.max(0.0, waterLossPerTick));
        next = redistribute(next, tuning);
        next = correctDilution(next, tuning);
        next = clearOverflow(next, tuning);
        return next;
    }

    // ---- readout ----------------------------------------------------------------------------

    /** Osmolality: solute over total water. {@code 0} only for an empty body. */
    public static double osmolality(State state) {
        double total = state.total();
        return total <= 0.0 ? 0.0 : state.solute() / total;
    }

    /** The clinical readings, derived from the state. See {@link Signals}. */
    public static Signals signals(State state) {
        double vascularFraction = state.vascular() / VASCULAR_SETPOINT;
        double tissueFraction = state.tissue() / TISSUE_SETPOINT;
        double totalFraction = state.total() / NOMINAL_TOTAL;
        double hypovolemia = clamp01(1.0 - vascularFraction);
        double overload = Math.max(0.0, state.vascular() / VASCULAR_CAPACITY - 1.0);
        return new Signals(vascularFraction, tissueFraction, totalFraction, osmolality(state),
                hypovolemia, overload);
    }

    /**
     * The volume the reservoir gave up between two states — the "recovery draw" the integration
     * layer charges against water, sodium and protein (D-051). Negative when the reservoir gained
     * water (a drink redistributing outward).
     */
    public static double tissueDraw(State before, State after) {
        return before.tissue() - after.tissue();
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
