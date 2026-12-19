package com.npcfarmer.villager;

import com.npcfarmer.NpcFarmerConfig;
import com.npcfarmer.npc.FakeServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/**
 * Shift + clic derecho (mano vacía) sobre un aldeano lo guarda en un huevo de aldeano vanilla.
 * Los datos van en "EntityTag", que es lo que vanilla ya lee al usar el huevo (también desde
 * un dispensador), así que el aldeano vuelve con su oficio, nivel, comercios y nombre.
 */
public final class VillagerCaptureEvents {
    /** Marca para reconocer los huevos creados por el mod */
    public static final String CAPTURED_KEY = "NpcFarmerVillager";

    /** Datos que no deben viajar con el aldeano */
    private static final List<String> STRIPPED_KEYS = List.of(
            "UUID", "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround",
            "PortalCooldown", "Leash", "Passengers", "SleepingX", "SleepingY", "SleepingZ",
            "HurtTime", "HurtByTimestamp", "DeathTime");

    private VillagerCaptureEvents() {}

    public static boolean isCaptured(ItemStack stack) {
        return stack.is(Items.VILLAGER_SPAWN_EGG) && stack.getTag() != null && stack.getTag().getBoolean(CAPTURED_KEY);
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();

        // Un huevo con aldeano no debe usarse sobre mobs (crearía un bebé y se perdería el aldeano guardado)
        if (isCaptured(held)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }

        if (!NpcFarmerConfig.VILLAGER_CAPTURE.get()) return;
        if (!(event.getTarget() instanceof Villager villager)) return;
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()) return;
        if (player instanceof FakeServerPlayer || player.isSpectator()) return;
        if (NpcFarmerConfig.VILLAGER_CAPTURE_EMPTY_HAND.get() && !held.isEmpty()) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!villager.isAlive() || villager.isRemoved()) return;
        if (villager.isTrading()) {
            player.displayClientMessage(Component.literal("Ese aldeano está comerciando.").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (villager.isPassenger() || villager.isVehicle()) {
            player.displayClientMessage(Component.literal("Baja al aldeano del vehículo primero.").withStyle(ChatFormatting.RED), true);
            return;
        }

        ItemStack egg = capture(villager, player);
        if (!player.getInventory().add(egg)) {
            player.drop(egg, false);
        }
        villager.level().playSound(null, villager.getX(), villager.getY(), villager.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.0F);
    }

    private static ItemStack capture(Villager villager, Player player) {
        if (villager.isSleeping()) villager.stopSleeping();
        if (villager.isLeashed()) villager.dropLeash(true, !player.getAbilities().instabuild);

        // Libera cama, bloque de trabajo y punto de reunión para que otros aldeanos puedan usarlos
        villager.releasePoi(MemoryModuleType.HOME);
        villager.releasePoi(MemoryModuleType.JOB_SITE);
        villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
        villager.releasePoi(MemoryModuleType.MEETING_POINT);

        CompoundTag data = villager.saveWithoutId(new CompoundTag());
        STRIPPED_KEYS.forEach(data::remove);
        data.putString("id", EntityType.getKey(villager.getType()).toString());

        ItemStack egg = new ItemStack(Items.VILLAGER_SPAWN_EGG);
        CompoundTag tag = egg.getOrCreateTag();
        tag.put("EntityTag", data);
        tag.putBoolean(CAPTURED_KEY, true);
        // Sin nombre personalizado en el ítem: vanilla se lo pondría al aldeano al soltarlo
        CompoundTag display = new CompoundTag();
        display.put("Lore", buildLore(villager));
        tag.put("display", display);

        // Se elimina antes de entregar el huevo: evita duplicados
        villager.discard();
        return egg;
    }

    private static ListTag buildLore(Villager villager) {
        VillagerData vd = villager.getVillagerData();
        ResourceLocation prof = BuiltInRegistries.VILLAGER_PROFESSION.getKey(vd.getProfession());
        String profKey = EntityType.VILLAGER.getDescriptionId() + "."
                + (!"minecraft".equals(prof.getNamespace()) ? prof.getNamespace() + "." : "") + prof.getPath();

        ListTag lore = new ListTag();
        if (villager.hasCustomName()) {
            lore.add(line(villager.getCustomName().copy().withStyle(ChatFormatting.AQUA)));
        }
        MutableComponent job = Component.translatable(profKey).withStyle(ChatFormatting.YELLOW);
        if (!villager.isBaby() && vd.getLevel() >= 1 && vd.getLevel() <= 5) {
            job.append(Component.literal(" - ").withStyle(ChatFormatting.GRAY))
               .append(Component.translatable("merchant.level." + vd.getLevel()).withStyle(ChatFormatting.GRAY));
        }
        lore.add(line(job));
        if (villager.isBaby()) {
            lore.add(line(Component.literal("Bebé").withStyle(ChatFormatting.GRAY)));
        }
        int offers = villager.getOffers().size();
        if (offers > 0) {
            lore.add(line(Component.literal("Comercios: " + offers).withStyle(ChatFormatting.GRAY)));
        }
        lore.add(line(Component.literal("Clic derecho en un bloque para soltarlo").withStyle(ChatFormatting.DARK_GRAY)));
        return lore;
    }

    private static StringTag line(MutableComponent c) {
        return StringTag.valueOf(Component.Serializer.toJson(c.withStyle(s -> s.withItalic(false))));
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || !isCaptured(event.getItemStack())) return;
        // Usar el huevo en un spawner lo convertiría en un spawner de aldeanos
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof SpawnerBlockEntity) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            event.getEntity().displayClientMessage(
                    Component.literal("No puedes usar un aldeano guardado en un spawner.").withStyle(ChatFormatting.RED), true);
        }
    }
}
