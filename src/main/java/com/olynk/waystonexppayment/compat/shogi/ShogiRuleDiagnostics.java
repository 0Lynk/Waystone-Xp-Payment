package com.olynk.waystonexppayment.compat.shogi;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.olynk.waystonexppayment.WaystoneXpPaymentMod;
import com.olynk.waystonexppayment.rules.RuleAudit;

import net.blay09.mods.shogi.common.ShogiRuleLoader;
import net.blay09.mods.shogi.common.effect.compose.AggregateEffect;
import net.blay09.mods.shogi.common.effect.compose.UseEffect;
import net.blay09.mods.shogi.common.parse.ShogiRuleParser;
import net.blay09.mods.shogi.effect.ShogiEffect;
import net.blay09.mods.shogi.scope.ShogiScope;
import net.blay09.mods.waystones.config.WaystonesRules;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Inspects and migrates the Waystones rule file for the native Shogi integration.
 *
 * <p>All verdicts come from {@link RuleAudit}; this class only decodes Shogi payloads with Shogi's own parser and
 * walks the compiled effect tree. Diagnostics never guess past a malformed rule, and only the explicit
 * {@code rules migrate confirm} command writes a file, after copying the original to a timestamped backup.
 */
public final class ShogiRuleDiagnostics {

    public static final String RULE_KEY = "waystones:warp_requirements";
    public static final String TEMPLATE_KEY = "waystone_xp_payment:fluid_warp_requirements";
    public static final String STANDARD_OPT_IN = "use('waystone_xp_payment:fluid_warp_requirements')";
    private static final Identifier RULE_ID = Identifier.fromNamespaceAndPath("waystones", "warp_requirements");
    private static final Identifier TEMPLATE_ID = Identifier.fromNamespaceAndPath(
            "waystone_xp_payment", "fluid_warp_requirements");
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static volatile Inspection lastInspection;
    private static volatile String lastLoggedKey = "";

    private ShogiRuleDiagnostics() {
    }

    public enum MigrationKind {
        WRITE,
        NO_CHANGE,
        REFUSED_CUSTOM,
        REFUSED_ERROR
    }

    public record Inspection(boolean configExists, boolean optInPresent, boolean customTopRule,
                             boolean templateOverridden, RuleAudit.Report report, List<String> errors,
                             List<String> differences) {
        public Inspection {
            errors = List.copyOf(errors);
            differences = List.copyOf(differences);
        }
    }

    public record Migration(MigrationKind kind, String reason, String targetPath, String backupPath,
                            List<String> diffLines, Inspection inspection) {
        public Migration {
            diffLines = List.copyOf(diffLines);
        }
    }

    public static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("waystones.rules.json");
    }

    /** Inspects the on-disk rule file without modifying it. */
    public static Inspection inspect(MinecraftServer server) {
        Path path = configPath();
        if (!Files.isRegularFile(path)) {
            return inertInspection(false, false);
        }
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return errorInspection(List.of(
                        path.getFileName() + " must contain a JSON object mapping rule ids to rule payloads"));
            }
            root = parsed.getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return errorInspection(List.of(
                    path.getFileName() + " could not be read as JSON: " + e.getMessage()));
        }
        boolean optInPresent = root.has(RULE_KEY);
        boolean templateOverridden = root.has(TEMPLATE_KEY);
        if (!optInPresent) {
            return inertInspection(true, templateOverridden);
        }
        JsonElement rawTop = root.get(RULE_KEY);
        boolean customTopRule = !isStandardOptIn(rawTop);
        ShogiScope scope = WaystonesRules.scope;
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
        Map<Identifier, ShogiEffect<?>> configEffects = new HashMap<>();
        Map<Identifier, String> configErrors = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            Identifier id = Identifier.tryParse(entry.getKey());
            if (id == null) {
                continue;
            }
            List<String> itemErrors = new ArrayList<>();
            ShogiEffect<?> decoded = decodePayload(scope, ops, entry.getValue(), itemErrors);
            if (decoded == null) {
                configErrors.put(id, String.join("; ", itemErrors));
            } else {
                configEffects.put(id, decoded);
            }
        }
        List<String> errors = new ArrayList<>();
        boolean topParseError = false;
        if (configErrors.containsKey(RULE_ID)) {
            topParseError = true;
            errors.add(RULE_KEY + ": " + configErrors.get(RULE_ID));
        }
        Map<Identifier, ShogiEffect<?>> datapack = ShogiRuleLoader.loadDatapackRules(
                server.registryAccess(), scope, server.getResourceManager());
        Analysis facts = new Analysis();
        ShogiEffect<?> top = configEffects.get(RULE_ID);
        if (top != null) {
            trace(top, configEffects, configErrors, datapack, new ArrayDeque<>(), facts, errors);
        }
        boolean parseError = topParseError || facts.parseError;
        RuleAudit.Facts auditFacts = new RuleAudit.Facts(facts.fluidPayment, facts.nativeXpCost,
                facts.damageItem, facts.cooldownCost, facts.unresolvedImport, facts.importCycle,
                facts.ruleMissing, parseError);
        RuleAudit.Report report = RuleAudit.audit(auditFacts);
        List<String> differences = new ArrayList<>();
        ShogiEffect<?> shippedTemplate = datapack.get(TEMPLATE_ID);
        if (shippedTemplate != null) {
            Analysis templateFacts = new Analysis();
            List<String> ignored = new ArrayList<>();
            trace(shippedTemplate, Map.of(), Map.of(), datapack, new ArrayDeque<>(), templateFacts, ignored);
            addDifferences(differences, templateFacts, facts);
        }
        return new Inspection(true, true, customTopRule, templateOverridden, report, errors, differences);
    }

    private static Inspection inertInspection(boolean configExists, boolean templateOverridden) {
        RuleAudit.Report report = RuleAudit.audit(
                new RuleAudit.Facts(false, false, false, false, false, false, false, false));
        return new Inspection(configExists, false, false, templateOverridden, report, List.of(), List.of());
    }

    private static Inspection errorInspection(List<String> errors) {
        RuleAudit.Report report = RuleAudit.audit(
                new RuleAudit.Facts(false, false, false, false, false, false, false, true));
        return new Inspection(true, false, false, false, report, errors, List.of());
    }

    private static boolean isStandardOptIn(JsonElement payload) {
        return payload != null && payload.isJsonPrimitive() && payload.getAsJsonPrimitive().isString()
                && payload.getAsString().trim().equals(STANDARD_OPT_IN);
    }

    private static ShogiEffect<?> decodePayload(ShogiScope scope, RegistryOps<JsonElement> ops,
            JsonElement payload, List<String> errors) {
        if (payload == null) {
            errors.add("rule payload is missing");
            return null;
        }
        if (payload.isJsonPrimitive() && payload.getAsJsonPrimitive().isString()) {
            DataResult<ShogiEffect<?>> result = ShogiRuleParser.parse(scope, ops, payload.getAsString());
            return unwrap(result, errors);
        }
        if (payload.isJsonObject()) {
            DataResult<ShogiEffect<?>> result = scope.getEffectCodec().parse(ops, payload);
            return unwrap(result, errors);
        }
        if (payload.isJsonArray()) {
            JsonArray array = payload.getAsJsonArray();
            List<ShogiEffect<?>> effects = new ArrayList<>();
            boolean ok = true;
            for (int i = 0; i < array.size(); i++) {
                List<String> itemErrors = new ArrayList<>();
                ShogiEffect<?> effect = decodePayload(scope, ops, array.get(i), itemErrors);
                if (effect == null) {
                    ok = false;
                    errors.add("entry " + i + ": " + String.join("; ", itemErrors));
                } else {
                    effects.add(effect);
                }
            }
            if (!ok) {
                return null;
            }
            return AggregateEffect.withAutoApplied(scope, ops, effects);
        }
        errors.add("expected a rule string, object, or array of rules");
        return null;
    }

    private static ShogiEffect<?> unwrap(DataResult<ShogiEffect<?>> result, List<String> errors) {
        ShogiEffect<?> effect = result.result().orElse(null);
        if (effect == null) {
            String message = result.error().map(DataResult.Error::message).orElse("invalid rule payload");
            errors.add(message);
        }
        return effect;
    }

    private static void trace(ShogiEffect<?> effect, Map<Identifier, ShogiEffect<?>> configEffects,
            Map<Identifier, String> configErrors, Map<Identifier, ShogiEffect<?>> datapack,
            Deque<Identifier> stack, Analysis facts, List<String> errors) {
        if (effect instanceof UseEffect use) {
            traceUse(use, configEffects, configErrors, datapack, stack, facts, errors);
            return;
        }
        recordEffect(effect.identifier(), facts);
        for (ShogiEffect<?> nested : effect.nestedEffects()) {
            if (nested != null) {
                trace(nested, configEffects, configErrors, datapack, stack, facts, errors);
            }
        }
    }

    private static void traceUse(UseEffect use, Map<Identifier, ShogiEffect<?>> configEffects,
            Map<Identifier, String> configErrors, Map<Identifier, ShogiEffect<?>> datapack,
            Deque<Identifier> stack, Analysis facts, List<String> errors) {
        Identifier imported = use.importedIdentifier();
        if (stack.contains(imported)) {
            facts.importCycle = true;
            errors.add("Rule import cycle at use('" + imported + "')");
            return;
        }
        if (configErrors.containsKey(imported)) {
            facts.parseError = true;
            errors.add("Rule " + imported + " from config/waystones.rules.json failed to parse: "
                    + configErrors.get(imported));
            return;
        }
        ShogiEffect<?> target = configEffects.get(imported);
        if (target == null) {
            target = datapack.get(imported);
        }
        if (target == null) {
            reportMissingImport(imported, facts, errors);
            return;
        }
        stack.addLast(imported);
        trace(target, configEffects, configErrors, datapack, stack, facts, errors);
        stack.removeLast();
    }

    private static void reportMissingImport(Identifier imported, Analysis facts, List<String> errors) {
        if (imported.equals(TEMPLATE_ID)) {
            facts.ruleMissing = true;
            errors.add("Bundled rule " + TEMPLATE_KEY + " was not found in the datapack");
        } else {
            facts.unresolvedImport = true;
            errors.add("Rule use('" + imported
                    + "') does not resolve to a datapack rule or config rule");
        }
    }

    private static void recordEffect(Identifier id, Analysis facts) {
        String effectPath = id.getPath();
        if (id.equals(FluidPaymentEffect.ID)) {
            facts.fluidPayment = true;
        } else if (effectPath.equals("xp_points_cost") || effectPath.equals("xp_level_cost")) {
            facts.nativeXpCost = true;
        } else if (effectPath.equals("damage_item")) {
            facts.damageItem = true;
        } else if (effectPath.equals("cooldown_cost")) {
            facts.cooldownCost = true;
        }
    }

    private static void addDifferences(List<String> differences, Analysis template, Analysis effective) {
        if (template.fluidPayment != effective.fluidPayment) {
            differences.add("fluid_payment effect: template=" + template.fluidPayment
                    + ", effective=" + effective.fluidPayment);
        }
        if (template.nativeXpCost != effective.nativeXpCost) {
            differences.add("native XP cost: template=" + template.nativeXpCost
                    + ", effective=" + effective.nativeXpCost);
        }
        if (template.damageItem != effective.damageItem) {
            differences.add("warp-stone damage_item: template=" + template.damageItem
                    + ", effective=" + effective.damageItem);
        }
        if (template.cooldownCost != effective.cooldownCost) {
            differences.add("inventory-button cooldown_cost: template=" + template.cooldownCost
                    + ", effective=" + effective.cooldownCost);
        }
    }

    private static final class Analysis {
        private boolean fluidPayment;
        private boolean nativeXpCost;
        private boolean damageItem;
        private boolean cooldownCost;
        private boolean unresolvedImport;
        private boolean importCycle;
        private boolean ruleMissing;
        private boolean parseError;
    }

    /** Logs the current state once per distinct outcome; called after datapack and server reloads. */
    public static void afterReload(MinecraftServer server) {
        Inspection inspection = inspect(server);
        lastInspection = inspection;
        String key = inspection.report().status() + "|" + inspection.optInPresent() + "|"
                + inspection.customTopRule() + "|" + inspection.templateOverridden() + "|"
                + String.join(";", inspection.errors());
        if (key.equals(lastLoggedKey)) {
            return;
        }
        lastLoggedKey = key;
        switch (inspection.report().status()) {
            case ACTIVE -> WaystoneXpPaymentMod.LOGGER.info(
                    "Waystones warp requirements now use {}", TEMPLATE_KEY);
            case INERT -> WaystoneXpPaymentMod.LOGGER.info(
                    "Waystones warp requirements are not opted into fluid payment. Add \"{}\": \"{}\" to {}",
                    RULE_KEY, STANDARD_OPT_IN, configPath());
            case CONFLICT -> WaystoneXpPaymentMod.LOGGER.error(
                    "Waystones rule conflict: fluid_payment and a native XP cost are both reachable; "
                    + "replace the default XP rules with {}. Details: {}", TEMPLATE_KEY, inspection.errors());
            case CUSTOM_UNVERIFIED -> WaystoneXpPaymentMod.LOGGER.warn(
                    "Custom Waystones rule for fluid payment could not be verified ({}); run "
                    + "/waystonexppayment rules check. Differences from the shipped template: {}",
                    inspection.report().findings(), inspection.differences());
            case ERROR -> WaystoneXpPaymentMod.LOGGER.error(
                    "Waystone XP Payment rule configuration error(s): {}", inspection.errors());
            default -> WaystoneXpPaymentMod.LOGGER.warn("Unhandled rule status {}", inspection.report().status());
        }
    }

    /** True when the opted-in rule is unreadable, so teleports are stopped instead of charged wrongly. */
    public static boolean blocksTeleports() {
        Inspection inspection = lastInspection;
        return inspection != null && inspection.optInPresent()
                && inspection.report().status() == RuleAudit.Status.ERROR;
    }

    public static Migration planMigration(MinecraftServer server) {
        return migrate(server, false);
    }

    public static Migration applyMigration(MinecraftServer server) {
        return migrate(server, true);
    }

    private static Migration migrate(MinecraftServer server, boolean apply) {
        Path path = configPath();
        String target = path.toString();
        Inspection inspection = inspect(server);
        if (!Files.isRegularFile(path)) {
            return migrateNewFile(path, target, inspection, apply);
        }
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return refused(path, target, inspection, MigrationKind.REFUSED_ERROR,
                        "rule file is not a JSON object", apply);
            }
            root = parsed.getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return refused(path, target, inspection, MigrationKind.REFUSED_ERROR,
                    "rule file is not valid JSON: " + e.getMessage(), apply);
        }
        return migrateExisting(path, root, target, inspection, apply);
    }

    private static Migration migrateNewFile(Path path, String target, Inspection inspection, boolean apply) {
        JsonObject proposed = new JsonObject();
        proposed.addProperty(RULE_KEY, STANDARD_OPT_IN);
        List<String> diff = diffLines("", PRETTY.toJson(proposed));
        if (!apply) {
            return new Migration(MigrationKind.WRITE, "create rule file with standard opt-in", target, null,
                    diff, inspection);
        }
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, PRETTY.toJson(proposed), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new Migration(MigrationKind.REFUSED_ERROR, "could not write " + target + ": " + e, target,
                    null, List.of(), inspection);
        }
        return new Migration(MigrationKind.WRITE, "created rule file", target, null, diff, inspection);
    }

    private static Migration migrateExisting(Path path, JsonObject root, String target, Inspection inspection,
            boolean apply) {
        boolean hasOverride = root.has(TEMPLATE_KEY);
        JsonElement top = root.get(RULE_KEY);
        if (top != null && isStandardOptIn(top)) {
            if (hasOverride) {
                return refused(path, target, inspection, MigrationKind.REFUSED_CUSTOM,
                        "custom override of " + TEMPLATE_KEY + " is present", apply);
            }
            return new Migration(MigrationKind.NO_CHANGE, "standard opt-in already present", target, null,
                    List.of(), inspection);
        }
        if (top != null) {
            return refused(path, target, inspection, MigrationKind.REFUSED_CUSTOM,
                    RULE_KEY + " is customised", apply);
        }
        if (hasOverride) {
            return refused(path, target, inspection, MigrationKind.REFUSED_CUSTOM,
                    "custom override of " + TEMPLATE_KEY + " is present", apply);
        }
        JsonObject proposed = root.deepCopy();
        proposed.addProperty(RULE_KEY, STANDARD_OPT_IN);
        List<String> diff = diffLines(PRETTY.toJson(root), PRETTY.toJson(proposed));
        String backup = backupPath(path);
        if (!apply) {
            return new Migration(MigrationKind.WRITE, "add standard opt-in", target, backup, diff, inspection);
        }
        try {
            Files.copy(path, Path.of(backup));
            Files.writeString(path, PRETTY.toJson(proposed), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new Migration(MigrationKind.REFUSED_ERROR, "could not back up or write " + target + ": " + e,
                    target, null, List.of(), inspection);
        }
        return new Migration(MigrationKind.WRITE, "added standard opt-in", target, backup, diff, inspection);
    }

    private static Migration refused(Path path, String target, Inspection inspection, MigrationKind kind,
            String reason, boolean apply) {
        String backup = backupPath(path);
        if (!apply) {
            return new Migration(kind, reason, target, backup, List.of(), inspection);
        }
        try {
            Files.copy(path, Path.of(backup));
        } catch (IOException e) {
            return new Migration(kind, reason + "; backup failed: " + e, target, null, List.of(), inspection);
        }
        return new Migration(kind, reason, target, backup, List.of(), inspection);
    }

    private static String backupPath(Path path) {
        String stamp = LocalDateTime.now().format(STAMP);
        String base = path.getFileName().toString() + "." + stamp;
        Path candidate = path.resolveSibling(base + ".bak");
        int suffix = 1;
        while (Files.exists(candidate)) {
            candidate = path.resolveSibling(base + "-" + suffix + ".bak");
            suffix++;
        }
        return candidate.toString();
    }

    private static List<String> diffLines(String before, String after) {
        List<String> b = lines(before);
        List<String> a = lines(after);
        int n = b.size();
        int m = a.size();
        if ((long) (n + 1) * (m + 1) > 1_000_000L) {
            return prefixed("+ ", a);
        }
        int[][] lcs = buildLcs(b, a);
        List<String> out = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            if (b.get(i).equals(a.get(j))) {
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                out.add("- " + b.get(i++));
            } else {
                out.add("+ " + a.get(j++));
            }
        }
        appendTail(out, "- ", b, i);
        appendTail(out, "+ ", a, j);
        return out;
    }

    private static List<String> lines(String text) {
        return text.isEmpty() ? List.of() : List.of(text.split("\\R", -1));
    }

    private static List<String> prefixed(String prefix, List<String> lines) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            out.add(prefix + line);
        }
        return out;
    }

    private static int[][] buildLcs(List<String> b, List<String> a) {
        int n = b.size();
        int m = a.size();
        int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = b.get(i).equals(a.get(j)) ? lcs[i + 1][j + 1] + 1
                        : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        return lcs;
    }

    private static void appendTail(List<String> out, String prefix, List<String> lines, int start) {
        for (int i = start; i < lines.size(); i++) {
            out.add(prefix + lines.get(i));
        }
    }
}
