package com.miejercito.criatura.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.List;

/** El huevo como bloque: se recoge a mano sin perder lo que lleva incubado, se toca para saber como esta y absorbe veneno. */
public class ShadowEggBlock extends BaseEntityBlock {
    /** Grietas, de 0 a 3. */
    public static final IntegerProperty CRACKS = IntegerProperty.create("grietas", 0, 3);
    private static final VoxelShape SHAPE = Block.box(1.5, 0, 1.5, 14.5, 16, 14.5);

    public ShadowEggBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CRACKS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> out) { out.add(CRACKS); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) { return false; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ShadowEgg(pos, state); }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, DragonContent.EGG_ENTITY.get(), ShadowEgg::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        if (!(level.getBlockEntity(pos) instanceof ShadowEgg egg)) return;
        CompoundTag tag = stack.getTagElement("Huevo");
        if (tag != null) egg.read(tag);
        if (by instanceof Player player) egg.adoptedBy(player);
    }

    private static ItemStack keep(ItemStack stack, @Nullable BlockEntity entity) {
        if (entity instanceof ShadowEgg egg) egg.write(stack.getOrCreateTagElement("Huevo"));
        return stack;
    }

    /** Siempre se recoge entero, con lo que lleve dentro. Mientras se abre, ya no. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity entity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (entity instanceof ShadowEgg egg && egg.isHatching()) return List.of();
        return List.of(keep(new ItemStack(this), entity));
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) { return new ItemStack(this); }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ShadowEgg egg && egg.isHatching() ? 0 : super.getDestroyProgress(state, player, level, pos);
    }

    /** Quien toca el huevo de una hembra se las ve con ella, este donde este. */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        super.playerWillDestroy(level, pos, state, player);
        if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof ShadowEgg egg) for (DragonSombrio d : DragonSenses.around(server, Vec3.atCenterOf(pos), 96)) {
            if (!egg.guardedBy(d) || d.kin(player)) continue;
            d.wakeful = 2400;
            d.provoked = 600;
            d.calm = 0;
            d.setTarget(player);
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof ShadowEgg egg)) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        boolean potion = stack.getItem() instanceof PotionItem && PotionUtils.getMobEffects(stack).stream().anyMatch(e -> e.getEffect() == MobEffects.POISON);
        if (potion || stack.is(DragonContent.VENOMOUS)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!egg.soak(potion ? 24000 : 9000)) {
                player.displayClientMessage(Component.translatable("msg.miejercito.huevo_sombrio.harto"), true);
                return InteractionResult.CONSUME;
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
                if (potion && !player.addItem(new ItemStack(Items.GLASS_BOTTLE))) player.drop(new ItemStack(Items.GLASS_BOTTLE), false);
            }
            ((ServerLevel) level).sendParticles(DragonContent.VENOM.get(), pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.01);
            level.playSound(null, pos, SoundEvents.HONEY_DRINK, SoundSource.BLOCKS, 0.7F, 0.6F);
            player.displayClientMessage(Component.translatable("msg.miejercito.huevo_sombrio.bebe"), true);
            return InteractionResult.CONSUME;
        }
        if (!stack.isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            level.playSound(null, pos, DragonContent.EGG_BEAT.get(), SoundSource.BLOCKS, 0.8F, 1);
            player.displayClientMessage(Component.translatable("msg.miejercito.huevo_sombrio." + egg.hint()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) { return true; }

    /** Un comparador lee lo que lleva incubado. */
    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) { return level.getBlockEntity(pos) instanceof ShadowEgg egg ? (int) Math.floor(egg.getProgress() * 15) : 0; }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return true; }

    public static final class EggItem extends BlockItem {
        EggItem(Block block, Item.Properties properties) { super(block, properties); }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.miejercito.huevo_sombrio").withStyle(ChatFormatting.DARK_PURPLE));
            CompoundTag tag = stack.getTagElement("Huevo");
            if (tag != null && tag.getDouble("Progress") > 0.02) lines.add(Component.translatable("tooltip.miejercito.huevo_sombrio.late").withStyle(ChatFormatting.GRAY));
        }
    }
}
