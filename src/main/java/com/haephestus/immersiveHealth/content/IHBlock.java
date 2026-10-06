package com.haephestus.immersiveHealth.content;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

/**
 * The base for the ported Health &amp; Disease blocks that are ordinary vanilla blocks.
 *
 * <p>Every one of the 14 non-fluid blocks has a horizontal {@code facing}, and four of them
 * additionally carry a {@code blockstate} variant. That second property is not decoration:
 * upstream ships up to nine distinct models for a single block — the medicine tank has six
 * and the thermostatic holder has nine — selected by that variant. A block registered
 * without it cannot resolve those variants, and a blockstate file whose variant keys name
 * a property the block does not have does not match any state, so the block renders as
 * nothing at all.
 *
 * <p><b>Why the variant is an {@code IntegerProperty} and not a boolean.</b> The first
 * content pass registered these as facing-only and separately invented
 * {@code medicinetank_2..6} and {@code tube_0..8} as distinct blocks to stand in for the
 * variants. Those names do not exist upstream — upstream has one {@code medicinetank} and
 * one {@code thermostaticholder} — so the port invented 16 registry entries and then could
 * not make them behave like the thing they were standing in for. The variants are on the
 * block where upstream puts them.
 *
 * <p><b>Behaviour is still inert, with exactly one exception.</b> These blocks place,
 * face, break and drop. None holds an inventory or processes anything, and none of them
 * exist to be machines. The single exception is the pathological examination table,
 * which opens a zero-slot analysis screen ({@link #use}).
 *
 * <p>D-020 held the menu back until the model it would display existed. That condition
 * is now met for <em>analysis</em> — {@code sim.BloodPanel} reports real numbers — so
 * D-025 lifts the hold for that one screen. It is deliberately lifted no further: a
 * screen with slots implies a block inventory, and D-011 rejected block inventories held
 * in raw NBT. When the table later needs real inventory, that belongs on the block
 * entity as a {@code MenuProvider}, not here.
 *
 * <p>The port is a namespace rename only. Upstream's logic is 720 {@code *Procedure}
 * classes keeping state in raw NBT with no capability layer; see D-011 and D-022 for why
 * that is reimplemented rather than reused.
 */
public class IHBlock extends Block {

    /**
     * Builds the menu provider a player is offered when they right-click this block.
     *
     * <p>Null for every block except the examination table, and {@link #use} returns
     * {@code PASS} for those — which is what "inert" means here: the block does not
     * consume the click, so it still breaks normally and does not swallow a sneak-click.
     */
    @FunctionalInterface
    public interface MenuFactory {
        /**
         * @param hand the hand the player used, so a factory that requires a specific item can
         *             consume it from the right stack rather than assuming a main-hand guess
         */
        @Nullable
        MenuProvider create(Level level, BlockPos pos, BlockState state, Player player,
                            InteractionHand hand);
    }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /**
     * {@code null} when the block has a single model, otherwise the variant property.
     *
     * <p>Assigned for later queries only. It is deliberately NOT what
     * {@link #createBlockStateDefinition} reads — see {@link #PENDING_VARIANT}.
     */
    @Nullable
    private final IntegerProperty variant;

    /**
     * The variant property for the block currently being constructed.
     *
     * <p><b>Why this exists.</b> {@code Block}'s constructor calls the overridden
     * {@code createBlockStateDefinition} while {@code super()} is still on the stack, which
     * is before any instance field of this class has been assigned. An override that reads
     * {@code this.variant} therefore always sees {@code null} at that moment, registers
     * {@code facing} alone, and the {@code setValue} that follows fails with "Cannot set
     * property blockstate as it does not exist in Block{...}". No amount of null-checking
     * fixes that, because the field is not late by accident — it is late by language rule.
     *
     * <p>So the property is stashed here by {@link #withVariant}, an expression evaluated
     * as an argument to {@code super()} and therefore live before the superclass runs.
     * {@link #createBlockStateDefinition} reads and immediately clears it.
     *
     * <p>Safe under concurrency: block construction happens on the loading thread during
     * registry events, one block at a time, and {@link #createBlockStateDefinition} reads
     * it without clearing, so the value survives from {@code withVariant} until the
     * subclass constructor body consumes it.
     */
    @Nullable
    private static IntegerProperty pendingVariant;

    private static Properties withVariant(Properties properties, VariantSpec spec) {
        pendingVariant = spec.property();
        return properties;
    }

    /**
     * A block with a single model.
     */
    public IHBlock(Properties properties) {
        this(properties, VariantSpec.NONE, null);
    }

    public IHBlock(Properties properties, VariantSpec variant) {
        this(properties, variant, null);
    }

    public IHBlock(Properties properties, MenuFactory menuFactory) {
        this(properties, VariantSpec.NONE, menuFactory);
    }

    /**
     * @param variant how many models this block has; {@link VariantSpec#NONE} means no
     *                {@code blockstate} property is registered at all.
     */
    public IHBlock(Properties properties, VariantSpec variant, @Nullable MenuFactory menuFactory) {
        super(withVariant(properties, variant));
        this.menuFactory = menuFactory;
        this.variant = pendingVariant;
        pendingVariant = null;
        // With no variant property, `any()` is already the facing default. Naming FACING
        // explicitly documents the intent and costs nothing.
        BlockState state = this.stateDefinition.any().setValue(FACING, Direction.NORTH);
        if (this.variant != null) {
            state = state.setValue(this.variant, 0);
        }
        registerDefaultState(state);

    }

    /**
     * How many models a block has, known before {@code super()} runs.
     *
     * <p>A record rather than an {@code int} so that {@link VariantSpec#NONE} is
     * self-describing at the call site — {@code new VariantSpec(1)} reads as "one model",
     * not "a variant of size one".
     */
    @Nullable
    private final MenuFactory menuFactory;

    /** Whether this block offers a screen at all. Six of the seven do not. */
    public boolean hasMenu() {
        return menuFactory != null;
    }

    /**
     * Opens this block's screen, if it has one.
     *
     * <p>Returns {@code PASS} rather than {@code CONSUME} when there is no menu, and
     * {@code SUCCESS} when there is. The asymmetry is deliberate: {@code PASS} lets the
     * click fall through to the block's other handlers, while {@code SUCCESS} tells the
     * client to swing the arm and stop — otherwise the client and server disagree about
     * whether the interaction was handled and the arm flickers.
     */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (menuFactory == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            // Nothing to do and nothing to guess: the server sends the open-screen packet, so
            // the client opening its own menu would be a second, unsynchronised path. Returning
            // SUCCESS is only the client-side acknowledgement.
            return InteractionResult.SUCCESS;
        }
        MenuProvider provider = menuFactory.create(level, pos, state, player, hand);
        if (provider == null) {
            // A provider that declines (missing sample, capabilities not attached yet, fake
            // player) must not consume the click — falling through lets the player try again.
            return InteractionResult.PASS;
        }
        // Player.openMenu returns void; only ServerPlayer exposes the Optional result. That is
        // fine here because the provider is already non-null and we are on the server.
        player.openMenu(provider);
        return InteractionResult.CONSUME;
    }

    public record VariantSpec(int count) {

        /** A block whose blockstate file has a single {@code facing} variant. */
        public static final VariantSpec NONE = new VariantSpec(1);

        public static VariantSpec of(int count) {
            if (count < 1) {
                throw new IllegalArgumentException("variantCount must be >= 1, got " + count);
            }
            return new VariantSpec(count);
        }

        /**
         * @return the {@code blockstate} property, or {@code null} if there is only one
         * model and so no variant property at all.
         */
        @Nullable
        public IntegerProperty property() {
            if (count == 1) {
                return null;
            }
            // The property name must match the blockstate file's variant keys exactly.
            return IntegerProperty.create("blockstate", 0, count - 1);
        }
    }

    /**
     * @return the variant property, or {@code null} if this block has only one model.
     */
    @Nullable
    public IntegerProperty variantProperty() {
        return variant;
    }

    public int variantCount() {
        return variant == null ? 1 : variant.getPossibleValues().size();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        // Read the stashed property, not `this.variant`: this runs from inside the Block
        // constructor, before this class's field initializers have executed.
        //
        // Do NOT clear it here. Clearing it in this method was the bug that made `variant`
        // permanently null: the Block constructor runs *before* the subclass constructor
        // body, so clearing here consumed the value before the line below could read it.
        // The subclass constructor is the sole owner of the lifecycle and clears it.
        IntegerProperty property = pendingVariant;
        if (property != null) {
            builder.add(property);
        }
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}