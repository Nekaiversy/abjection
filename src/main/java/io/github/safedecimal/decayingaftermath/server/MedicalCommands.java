package io.github.safedecimal.decayingaftermath.server;

import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.network.Try3dPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** /abjection command suite (heal, status, profile, set stats/mental/parts, devices) plus /heal, /aftermath, /awake, /enable2dsystem. */
public final class MedicalCommands {
    private static final Set<UUID> ENABLED_2D = new HashSet<>();
    private static boolean registered;
    private MedicalCommands() { }

    public static boolean is2dEnabled(UUID uuid) {
        return uuid != null && ENABLED_2D.contains(uuid);
    }

    public static void register() {
        if (registered) return;
        registered = true;
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            dispatcher.register(Commands.literal("ragdoll").executes(c -> io.github.safedecimal.decayingaftermath.ragdola.RagWorld.fall(c.getSource().getPlayerOrException())));
            dispatcher.register(targetable(Commands.literal("heal")
                    .requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                    .executes(context -> execHeal(context.getSource()))));
            dispatcher.register(targetable(Commands.literal("suicide")
                    .executes(context -> execSuicide(context.getSource()))));

            dispatcher.register(Commands.literal("awake")
                    .executes(context -> execAwake(context.getSource())));

            dispatcher.register(Commands.literal("enableoldinventory").executes(c -> inventoryMode(c.getSource(), true)));
            dispatcher.register(Commands.literal("disableoldinventory").executes(c -> inventoryMode(c.getSource(), false)));

            dispatcher.register(Commands.literal("enable2dsystem")
                    .executes(context -> execEnable2d(context.getSource())));

            dispatcher.register(Commands.literal("revivenow")
                    .requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                    .executes(context -> execReviveNow(context.getSource(), java.util.List.of(context.getSource().getPlayerOrException())))
                    .then(Commands.argument("targets", EntityArgument.players())
                            .executes(context -> execReviveNow(context.getSource(), EntityArgument.getPlayers(context, "targets")))));

            dispatcher.register(buildRoot("aftermath"));
            var root = buildRoot("abjection");
            root.then(Commands.literal("suicide").executes(c -> execSuicide(c.getSource())));
            var abjection = dispatcher.register(targetable(root));
            // A leading name defaults to status, or continues with the normal subcommands.
            abjection.addChild(Commands.argument("player", EntityArgument.player())
                    .requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                    .executes(c -> execStatus(asTarget(c)))
                    .redirect(abjection, MedicalCommands::asTarget).build());
        });
    }

    private static CommandSourceStack asTarget(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        var source = checkGamemaster(ctx.getSource());
        var player = EntityArgument.getPlayer(ctx, "player");
        // Preserve the operator's permissions and output channel, only change the patient.
        return source.withEntity(player);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> targetable(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.getArguments().forEach(MedicalCommands::addTarget);
        if (root.getCommand() != null) root.then(targetArgument(root.getCommand()));
        return root;
    }

    private static void addTarget(CommandNode<CommandSourceStack> node) {
        node.getChildren().forEach(MedicalCommands::addTarget);
        if (node.getCommand() != null) node.addChild(targetArgument(node.getCommand()));
    }

    private static CommandNode<CommandSourceStack> targetArgument(com.mojang.brigadier.Command<CommandSourceStack> action) {
        return Commands.argument("player", EntityArgument.player())
                .requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                .executes(c -> action.run(c.copyFor(asTarget(c)))).build();
    }

    private static int execSuicide(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!player.isAlive() || ServerAftermathSystem.active(player)) return 0;
        ServerMedicalSystem.killMedically(player, player.damageSources().genericKill());
        source.sendSuccess(() -> Component.translatable("commands.kill.success.single", player.getDisplayName()), true);
        return 1;
    }

    private static int inventoryMode(CommandSourceStack source, boolean legacy) throws CommandSyntaxException {
        source.getPlayerOrException().setAttached(ServerBackpackSystem.LEGACY, legacy);
        source.sendSuccess(() -> Component.translatable(legacy ? "abjection.inventory.old_enabled" : "abjection.inventory.old_disabled"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(String rootName) {
        var root = Commands.literal(rootName);

        root.then(Commands.literal("heal")
                .requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                .executes(context -> execHeal(context.getSource())));

        root.then(Commands.literal("status").executes(context -> execStatus(context.getSource())));
        root.then(Commands.literal("profile").executes(context -> execProfile(context.getSource())));
        root.then(Commands.literal("unlock_recipes")
                .requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                .executes(context -> {
                    var source = checkGamemaster(context.getSource());
                    var player = source.getPlayerOrException();
                    var body = ServerMedicalSystem.get(player);
                    body.unlockAllChemRecipes();
                    ServerMedicalSystem.syncNow(player);
                    source.sendSuccess(() -> Component.literal("Abjection: все химические рецепты изучены."), false);
                    return 1;
                }));
        root.then(Commands.literal("awake").executes(context -> execAwake(context.getSource())));

        var removeTourniquet = Commands.literal("remove_tourniquet");
        for (BodyPart part : BodyPart.values()) {
            if (part.isLimb()) {
                removeTourniquet.then(Commands.literal(part.name().toLowerCase(Locale.ROOT)).executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    if (!MedicalNetwork.removeDevice(player, part, TreatmentKind.TOURNIQUET)) return 0;
                    context.getSource().sendSuccess(() -> Component.translatable("abjection.report.tourniquet_removed",
                            Component.translatable(part.translationKey())), false);
                    return 1;
                }));
            }
        }
        var removeSplint = Commands.literal("remove_splint");
        for (BodyPart part : BodyPart.values()) {
            if (part.isLimb()) {
                removeSplint.then(Commands.literal(part.name().toLowerCase(Locale.ROOT)).executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    if (!MedicalNetwork.removeDevice(player, part, TreatmentKind.SPLINT)) return 0;
                    context.getSource().sendSuccess(() -> Component.translatable("abjection.report.splint_removed",
                            Component.translatable(part.translationKey())), false);
                    return 1;
                }));
            }
        }
        root.then(removeTourniquet);
        root.then(removeSplint);
        root.then(buildSetBranch());
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSetBranch() {
        var set = Commands.literal("set").requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)));

        set.then(Commands.literal("mood")
                .then(Commands.argument("percent", FloatArgument.floatArg(-100f, 100f))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            float val = FloatArgument.getFloat(ctx, "percent");
                            b.saveState().survivalState().snapshot();
                            var m = mental(b);
                            m.adminSetMood(val / 100f);
                            return "Настроение: " + Math.round(val) + "%";
                        }))));

        var dep = Commands.literal("depression");
        for (DepressionType type : DepressionType.values()) {
            dep.then(Commands.literal(type.id())
                    .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                        mental(b).adminSetDepression(type);
                        return "Депрессия: " + type.id();
                    })));
        }
        set.then(dep);

        set.then(Commands.literal("ptsd")
                .then(Commands.argument("percent", FloatArgument.floatArg(0f, 100f))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            float val = FloatArgument.getFloat(ctx, "percent");
                            mental(b).adminSetPtsd(val / 100f);
                            return "ПТСР: " + Math.round(val) + "%";
                        }))));

        set.then(Commands.literal("deaths")
                .then(Commands.argument("count", IntegerArgument.integer(0, 1_000_000))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            int count = IntegerArgument.getInteger(ctx, "count");
                            mental(b).adminSetDeaths(count);
                            return "Память о смертях: " + count;
                        }))));

        set.then(percentStat("blood", (b, v) -> b.adminSetVitals(v, Float.NaN, Float.NaN, Float.NaN), "Кровь"));
        set.then(percentStat("oxygen", (b, v) -> b.adminSetVitals(Float.NaN, v, Float.NaN, Float.NaN), "Кислород"));
        set.then(percentStat("energy", (b, v) -> b.adminSetVitals(Float.NaN, Float.NaN, v, Float.NaN), "Энергия"));
        set.then(percentStat("brain", (b, v) -> b.adminSetVitals(Float.NaN, Float.NaN, Float.NaN, v), "Мозг"));
        set.then(percentStat("hydration", (b, v) -> survival(b).adminSetSurvival(v, Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN), "Вода"));
        set.then(percentStat("nutrition", (b, v) -> survival(b).adminSetSurvival(Float.NaN, v, Float.NaN, Float.NaN, Float.NaN, Float.NaN), "Питание"));
        set.then(percentStat("fatigue", (b, v) -> survival(b).adminSetSurvival(Float.NaN, Float.NaN, Float.NaN, v, Float.NaN, Float.NaN), "Усталость"));

        set.then(Commands.literal("temperature")
                .then(Commands.argument("celsius", FloatArgument.floatArg(25f, 45f))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            float temp = FloatArgument.getFloat(ctx, "celsius");
                            survival(b).adminSetSurvival(Float.NaN, Float.NaN, temp, Float.NaN, Float.NaN, Float.NaN);
                            return String.format(Locale.ROOT, "Температура: %.1f°C", temp);
                        }))));

        set.then(Commands.literal("toxin")
                .then(Commands.argument("percent", FloatArgument.floatArg(0f, 300f))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            float val = FloatArgument.getFloat(ctx, "percent");
                            survival(b).adminSetSurvival(Float.NaN, Float.NaN, Float.NaN, Float.NaN, val / 100f, Float.NaN);
                            return "Токсины: " + Math.round(val) + "%";
                        }))));

        set.then(Commands.literal("radiation")
                .then(Commands.argument("gy", FloatArgument.floatArg(0f, 100f))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            float val = FloatArgument.getFloat(ctx, "gy");
                            survival(b).adminSetSurvival(Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN, val);
                            return String.format(Locale.ROOT, "Радиация: %.2f Гр", val);
                        }))));

        var partCmd = Commands.literal("part");
        for (BodyPart part : BodyPart.values()) {
            var pNode = Commands.literal(part.name().toLowerCase(Locale.ROOT));
            for (String field : new String[]{"integrity", "pain", "bleeding", "infection", "burn"}) {
                pNode.then(Commands.literal(field)
                        .then(Commands.argument("percent", FloatArgument.floatArg(0f, 100f))
                                .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                                    float val = FloatArgument.getFloat(ctx, "percent");
                                    b.adminSetPart(part, field, val / 100f);
                                    return part.name() + " " + field + ": " + Math.round(val) + "%";
                                }))));
            }
            partCmd.then(pNode);
        }
        set.then(partCmd);

        var fracCmd = Commands.literal("fracture");
        for (BodyPart part : BodyPart.values()) {
            if (!part.isLimb()) continue;
            fracCmd.then(Commands.literal(part.name().toLowerCase(Locale.ROOT))
                    .then(Commands.argument("state", BooleanArgument.bool())
                            .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                                boolean v = BooleanArgument.getBool(ctx, "state");
                                b.adminSetFracture(part, v);
                                return part.name() + " перелом: " + v;
                            }))));
        }
        for (BodyPart part : BodyPart.values()) {
            if (!part.isLimb()) continue;
            for (int site : new int[]{LimbState.UPPER,LimbState.JOINT,LimbState.LOWER,LimbState.END}) {
                String side=part==BodyPart.LEFT_ARM || part==BodyPart.LEFT_LEG ? "left_" : "right_";
                String key=LimbState.locationKey(part,site);
                String label=side+key.substring(key.lastIndexOf('.')+1);
                fracCmd.then(Commands.literal(label).executes(ctx -> updateBody(ctx.getSource(), (p,b) -> {
                    b.adminSetFracture(part,true,site);
                    return label+" = "+((b.snapshot().part(part).limb().fractures() & site)!=0);
                })));
            }
        }
        set.then(fracCmd);

        var splintCmd = Commands.literal("splint");
        for (BodyPart part : BodyPart.values()) {
            if (!part.isLimb()) continue;
            splintCmd.then(Commands.literal(part.name().toLowerCase(Locale.ROOT))
                    .then(Commands.argument("state", BooleanArgument.bool())
                            .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                                boolean v = BooleanArgument.getBool(ctx, "state");
                                b.adminSetSplint(part, v);
                                return part.name() + " шина: " + v;
                            }))));
        }
        set.then(splintCmd);

        var modeCmd = Commands.literal("mode");
        for (BodySnapshot.Mode m : new BodySnapshot.Mode[]{
                BodySnapshot.Mode.CONSCIOUS, BodySnapshot.Mode.UNCONSCIOUS,
                BodySnapshot.Mode.LAST_STANDING, BodySnapshot.Mode.DYING}) {
            modeCmd.then(Commands.literal(m.name().toLowerCase(Locale.ROOT))
                    .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                        b.adminSetMode(m);
                        return "Режим: " + m.name();
                    })));
        }
        set.then(modeCmd);

        return set;
    }

    private interface FloatApplier { void apply(BodyModel body, float fraction); }

    private static LiteralArgumentBuilder<CommandSourceStack> percentStat(String name, FloatApplier applier, String label) {
        return Commands.literal(name)
                .then(Commands.argument("percent", FloatArgument.floatArg(0f, 100f))
                        .executes(ctx -> updateBody(ctx.getSource(), (p, b) -> {
                            float val = FloatArgument.getFloat(ctx, "percent");
                            applier.apply(b, val / 100f);
                            return label + ": " + Math.round(val) + "%";
                        })));
    }

    private interface BodyMutation { String apply(ServerPlayer player, BodyModel body); }

    private static int updateBody(CommandSourceStack source, BodyMutation mutation) throws CommandSyntaxException {
        checkGamemaster(source);
        var player = source.getPlayerOrException();
        var body = ServerMedicalSystem.get(player);
        String summary = mutation.apply(player, body);
        ServerMedicalSystem.syncNow(player);
        source.sendSuccess(() -> Component.literal("Abjection: " + summary), false);
        return 1;
    }

    private static MentalHealthModel mental(BodyModel body) {
        return body.survival().mental();
    }

    private static SurvivalModel survival(BodyModel body) {
        return body.survival();
    }

    private static CommandSourceStack checkGamemaster(CommandSourceStack source) throws CommandSyntaxException {
        // Re-check in the executor too: a conflicting third-party command tree must not weaken access.
        if (!Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)).test(source)) {
            throw new SimpleCommandExceptionType(Component.translatable("commands.generic.permission")).create();
        }
        return source;
    }

    private static int execHeal(CommandSourceStack source) throws CommandSyntaxException {
        checkGamemaster(source);
        var player = source.getPlayerOrException();
        if (!player.isAlive()) {
            throw new SimpleCommandExceptionType(Component.translatable("abjection.heal.dead")).create();
        }
        ServerMedicalSystem.healFully(player);
        source.sendSuccess(() -> Component.translatable("abjection.heal.done"), false);
        return 1;
    }

    private static int execAwake(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!ServerMedicalSystem.wakeFromSleep(player)) {
            source.sendFailure(Component.translatable("abjection.sleep.awake_denied"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("abjection.sleep.awake_done"), false);
        return 1;
    }

    private static int execEnable2d(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        boolean use2d = !ENABLED_2D.remove(player.getUUID());
        if (use2d) ENABLED_2D.add(player.getUUID());
        if (ServerPlayNetworking.canSend(player, Try3dPayload.TYPE)) {
            ServerPlayNetworking.send(player, new Try3dPayload(!use2d));
        }
        source.sendSuccess(() -> Component.translatable(use2d ? "abjection.2d.enabled" : "abjection.2d.disabled"), false);
        return 1;
    }

    private static int execProfile(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var s = ServerMedicalSystem.get(player).snapshot().survival();
        CharacterProfile profile = CharacterProfile.fromUuid(player.getUUID())
                .withAcquired(s.acquiredPhobiasMask(), s.acquiredDislikesMask(), s.nyctophobiaOvercome());
        source.sendSuccess(() -> Component.literal("Характер: " + profile.trait().labelRu), false);
        source.sendSuccess(() -> Component.literal("Фобии: " + profile.phobiasText()), false);
        source.sendSuccess(() -> Component.literal("Любит: " + profile.likesText()), false);
        source.sendSuccess(() -> Component.literal("Ненавидит: " + profile.dislikesText()), false);
        return 1;
    }

    private static int execReviveNow(CommandSourceStack source, java.util.Collection<ServerPlayer> targets) throws CommandSyntaxException {
        checkGamemaster(source);
        int count = 0;
        for (ServerPlayer target : targets) {
            ServerMedicalSystem.reviveNow(target);
            count++;
        }
        int finalCount = count;
        if (finalCount == 1) {
            ServerPlayer only = targets.iterator().next();
            source.sendSuccess(() -> Component.translatable("abjection.revivenow.done", only.getDisplayName()), true);
        } else {
            source.sendSuccess(() -> Component.translatable("abjection.revivenow.done_multiple", finalCount), true);
        }
        return count;
    }

    private static int execStatus(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var body = ServerMedicalSystem.get(player).snapshot();
        var s = body.survival();
        source.sendSuccess(() -> Component.translatable("abjection.report.vitals",
                Math.round(body.blood() * 100), Math.round(body.oxygen() * 100), Math.round(s.hydration() * 100),
                Math.round(s.nutrition() * 100), String.format(Locale.ROOT, "%.1f", s.temperature()),
                Math.round(s.encumbrance() * 100), Math.round(s.redCells() * 100), Math.round(s.plasma() * 100),
                Math.round(s.iron() * 100), Math.round(s.hemoglobin() * 100)), false);
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "Психика: настроение %d%% | депрессия: %s | ПТСР: %d%% | смертей в памяти: %d",
                Math.round(MedicalPhysiology.mood(body) * 100), s.depression().id(),
                Math.round(s.ptsdLoad() * 100), s.rememberedDeaths())), false);
        CharacterProfile profile = CharacterProfile.fromUuid(player.getUUID())
                .withAcquired(s.acquiredPhobiasMask(), s.acquiredDislikesMask(), s.nyctophobiaOvercome());
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "Характер: %s | Фобии: %s | Любит: %s | Ненавидит: %s",
                profile.trait().labelRu, profile.phobiasText(), profile.likesText(), profile.dislikesText())), false);
        for (BodyPart part : BodyPart.values()) {
            var p = body.part(part);
            if (p.integrity() < .999f || p.infection() > 0 || p.fractured() || p.foreignBody()) {
                source.sendSuccess(() -> Component.translatable("abjection.report.part",
                        Component.translatable(part.translationKey()), Math.round(p.integrity() * 100),
                        Math.round(p.bleeding() * 100), Math.round(p.infection() * 100),
                        Component.translatable(p.fractured() ? "abjection.report.fractured" : "abjection.report.no_fracture"),
                        Component.translatable(p.foreignBody() ? "abjection.report.foreign" : "abjection.report.no_foreign")), false);
            }
        }
        return 1;
    }
}
