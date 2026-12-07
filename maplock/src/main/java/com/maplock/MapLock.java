package com.maplock;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

public class MapLock implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("maplock");

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(LockStorage::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LockStorage.unload());

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("maplock")
                .then(Commands.literal("lock").executes(MapLock::lockHeld))
                .then(Commands.literal("unlock")
                    .executes(ctx -> unlock(ctx, heldMapId(ctx)))
                    .then(Commands.argument("id", IntegerArgumentType.integer(0))
                        .executes(ctx -> unlock(ctx, IntegerArgumentType.getInteger(ctx, "id")))))
                .then(Commands.literal("area").executes(MapLock::lockArea))
                .then(Commands.literal("unarea").executes(MapLock::unlockArea))
                .then(Commands.literal("info").executes(MapLock::info))
                .then(Commands.literal("list").executes(MapLock::list))));

        LOGGER.info("MapLock загружен");
    }

    // ---------- карты ----------

    /** id карты в главной руке игрока, или -1. */
    private static int heldMapId(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        MapId id = stack.get(DataComponents.MAP_ID);
        if (id == null) {
            ctx.getSource().sendFailure(Component.literal("Возьмите заполненную карту в главную руку."));
            return -1;
        }
        return id.id();
    }

    private static int lockHeld(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int id = heldMapId(ctx);
        if (id < 0) return 0;
        if (LockStorage.owner(id) != null) {
            ctx.getSource().sendFailure(Component.literal("Карта #" + id + " уже защищена от копирования."));
            return 0;
        }
        LockStorage.lock(id, ctx.getSource().getPlayerOrException().getUUID());
        ctx.getSource().sendSuccess(() -> Component.literal("Карта #" + id + " защищена: копировать её больше нельзя."), false);
        return 1;
    }

    private static int unlock(CommandContext<CommandSourceStack> ctx, int id) throws CommandSyntaxException {
        if (id < 0) return 0;
        CommandSourceStack src = ctx.getSource();
        UUID owner = LockStorage.owner(id);
        if (owner == null) {
            src.sendFailure(Component.literal("Карта #" + id + " не защищена."));
            return 0;
        }
        boolean console = src.getEntity() == null;
        if (!console && !src.getPlayerOrException().getUUID().equals(owner)) {
            src.sendFailure(Component.literal("Снять защиту с карты #" + id + " может только тот, кто её поставил."));
            return 0;
        }
        LockStorage.unlock(id);
        src.sendSuccess(() -> Component.literal("С карты #" + id + " снята защита: её снова можно копировать."), false);
        return 1;
    }

    // ---------- зоны ----------

    private static String bounds(ServerPlayer p) {
        int cx = LockStorage.cell(p.getBlockX()), cz = LockStorage.cell(p.getBlockZ());
        int x1 = cx * 128 - 64, z1 = cz * 128 - 64;
        return "X " + x1 + ".." + (x1 + 127) + ", Z " + z1 + ".." + (z1 + 127);
    }

    private static int lockArea(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String key = LockStorage.areaKey(p.level(), p.getBlockX(), p.getBlockZ());
        if (LockStorage.areaOwner(key) != null) {
            ctx.getSource().sendFailure(Component.literal("Эта зона уже защищена (" + bounds(p) + ")."));
            return 0;
        }
        LockStorage.lockArea(key, p.getUUID());
        String b = bounds(p);
        ctx.getSource().sendSuccess(() -> Component.literal(
            "Зона защищена: " + b + ". Другие игроки не смогут здесь заполнять чистые карты."), false);
        return 1;
    }

    private static int unlockArea(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String key = LockStorage.areaKey(p.level(), p.getBlockX(), p.getBlockZ());
        UUID owner = LockStorage.areaOwner(key);
        if (owner == null) {
            ctx.getSource().sendFailure(Component.literal("Эта зона не защищена."));
            return 0;
        }
        if (!owner.equals(p.getUUID())) {
            ctx.getSource().sendFailure(Component.literal("Снять защиту с зоны может только тот, кто её поставил."));
            return 0;
        }
        LockStorage.unlockArea(key);
        String b = bounds(p);
        ctx.getSource().sendSuccess(() -> Component.literal("С зоны " + b + " снята защита."), false);
        return 1;
    }

    // ---------- информация ----------

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        boolean area = LockStorage.areaOwner(LockStorage.areaKey(p.level(), p.getBlockX(), p.getBlockZ())) != null;
        MapId id = p.getMainHandItem().get(DataComponents.MAP_ID);
        String mapText = id == null ? "в руке нет заполненной карты"
            : "карта #" + id.id() + (LockStorage.isLocked(id.id()) ? " защищена" : " не защищена");
        String text = "Зона " + bounds(p) + (area ? " защищена" : " не защищена") + "; " + mapText + ".";
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        UUID me = src.getEntity() == null ? null : src.getEntity().getUUID();
        StringBuilder maps = new StringBuilder();
        LockStorage.all().forEach((id, owner) -> {
            if (me == null || me.equals(owner)) maps.append(maps.isEmpty() ? "#" : ", #").append(id);
        });
        long areas = LockStorage.allAreas().values().stream()
            .filter(owner -> me == null || me.equals(owner)).count();
        String text = (maps.isEmpty() ? "Защищённых карт нет." : "Защищённые карты: " + maps + ".")
            + " Защищённых зон: " + areas + ".";
        src.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
