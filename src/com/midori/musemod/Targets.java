package com.midori.musemod;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.FieldMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.FieldData;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.result.UsingFieldData;

final class Targets {
    private static final String STORE = "com.facebook.aura.widgets.homescreen.WidgetFileStore";
    private static final String REPO = "com.facebook.aura.subscription.repo.AuraSubscriptionRepository";
    static final String ENTRY = "com.facebook.aura.navigation.key.SubscriptionPaywallEntryPoint";
    static final String REST = "com.facebook.aura.status.view.AvatarRestingSurfaceKt";
    private static final String STATE = "androidx.compose.runtime.MutableState";
    private static final String FUNCTION = "kotlin.jvm.functions.Function1";
    private final DexKitBridge dex;
    private final Properties result = new Properties();

    private Targets(DexKitBridge dex) {
        this.dex = dex;
    }

    static Properties resolve(String apk) {
        try (DexKitBridge dex = DexKitBridge.create(apk)) {
            dex.setThreadNum(2);
            Targets t = new Targets(dex);
            t.group("widget", t::widget);
            t.group("widgetBackground", t::widgetBackground);
            t.group("ask", t::ask);
            t.group("session", t::session);
            t.group("nav", t::nav);
            t.group("usage", t::usage);
            t.group("reset", t::reset);
            t.group("graphics", t::graphics);
            t.group("pill", t::pill);
            t.group("rest", t::rest);
            t.group("call", t::call);
            t.group("takeover", t::takeover);
            t.group("avatar", t::avatar);
            t.group("widgetCorner", t::widgetCorner);
            t.group("callButton", t::callButton);
            t.group("avatarSize", t::avatarSize);
            t.group("composePref", t::composePref);
            t.group("tabs", t::tabs);
            t.group("tabBar", t::tabBar);
            t.group("panel", t::panel);
            t.group("rail", t::rail);
            t.group("survey", () -> t.method("survey", t.named("com.facebook.aura.survey.HatchSurveyLauncher").getMethods().stream()
                .filter(m -> m.getParamCount() == 4 && m.getReturnTypeName().equals("java.lang.Object")
                    && m.getParamTypeNames().get(1).endsWith(".HatchSurveyPlacement"))));
            t.group("rating", () -> t.method("rating", t.logging("Requesting Google Play in-app review for trigger=%s", 2)));
            t.group("nudge", () -> t.method("nudge", t.logging("Eligibility check failed for nudge=%s", 5)));
            t.group("offers", () -> t.method("offers", t.named("com.facebook.aura.announcements.repo.PlacedOffersJson").getMethods()
                .stream().filter(m -> m.getName().equals("<init>") && m.getParamCount() == 4)));
            t.group("voicePromo", () -> t.method("voicePromo", t.named("com.facebook.aura.partners.voice.infra.VoiceAnnouncementRepository")
                .getMethods().stream().filter(m -> m.getParamCount() == 0 && m.getReturnTypeName().equals("boolean")
                    && m.getUsingStrings().contains("voice_announcement_control_exposed"))));
            t.group("chatText", t::chatText);
            t.group("materialColors", t::materialColors);
            t.group("materialSearch", t::materialSearch);
            t.group("pillText", t::pillText);
            t.group("pillLayer", t::pillLayer);
            t.group("pillSurface", t::pillSurface);
            t.group("drawerEntry", t::drawerEntry);
            t.group("agentFiles", t::agentFiles);
            t.group("networkChats", t::networkChats);
            t.group("peerImages", t::peerImages);
            t.group("gift", () -> t.header("gift", "hatch-invite-friends-button"));
            t.group("plans", () -> t.header("plans", "hatch-subscription-upsell-button"));
            t.group("usageCta", t::usageCta);
            t.group("size", () -> t.method("size", t.find(MethodMatcher.create().name("<init>")
                .paramTypes(FUNCTION, "float", "float", "float", "float", "boolean"))
                .filter(m -> m.getInvokes().stream().allMatch(i -> i.getClassName().equals("java.lang.Object")))));
            t.group("drawer", () -> t.leaf("drawer", "hatch-side-panel-upgrade-button"));
            t.group("statusLink", t::statusLink);
            t.group("banner", t::banner);
            t.group("fallback", () -> t.leaf("fallback", "composer_fallback:"));
            return t.result;
        }
    }

    private void group(String name, Runnable resolve) {
        try {
            resolve.run();
        } catch (RuntimeException e) {
            result.setProperty("error." + name, Hooks.describe(e));
        }
    }

    private static <T> T one(String target, Stream<T> matches) {
        List<T> list = matches.distinct().collect(Collectors.toList());
        if (list.size() != 1) throw new IllegalStateException(target + " matches=" + list.size());
        return list.get(0);
    }

    private ClassData named(String name) {
        ClassData type = dex.getClassData(name);
        if (type == null) throw new IllegalStateException(name);
        return type;
    }

    private Stream<MethodData> find(MethodMatcher matcher) {
        return dex.findMethod(FindMethod.create().matcher(matcher)).stream();
    }

    // Captured variables keep their names, while Compose keys change with any edit of the source file.
    private Stream<MethodData> lambda(int params, String... captured) {
        ClassMatcher type = ClassMatcher.create();
        for (String name : captured) type.addFieldForName(name);
        return find(MethodMatcher.create().name("invoke").declaredClass(type)
            .paramTypes(Collections.nCopies(params, "java.lang.Object").toArray(new String[0])));
    }

    private static Stream<FieldData> fields(MethodData m) {
        return m.getUsingFields().stream().map(UsingFieldData::getField);
    }

    private static boolean params(MethodData m, String... types) {
        return m.getParamTypeNames().equals(Arrays.asList(types));
    }

    private MethodData method(String key, Stream<MethodData> matches) {
        MethodData m = one(key, matches);
        result.setProperty(key, m.getDescriptor());
        return m;
    }

    private void widget() {
        method("bitmap", named(STORE).getMethods().stream()
            .filter(m -> params(m, "android.content.Context", "java.lang.String")
                && m.getReturnTypeName().equals("android.graphics.Bitmap")
                && m.getInvokes().stream().anyMatch(i -> i.getName().equals("decodeFile"))));
    }

    private void widgetBackground() {
        MethodData toString = one("background modifier", find(MethodMatcher.create().name("toString")
            .usingStrings("BackgroundModifier(colorProvider=")));
        ClassData modifier = toString.getDeclaredClass();
        MethodData ctor = one("background modifier constructor", modifier.getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 1));
        String colorProvider = ctor.getParamTypeNames().get(0);
        MethodData apply = method("widgetBgApply", modifier.getMethods().stream()
            .filter(m -> Modifier.isStatic(m.getModifiers()) && m.getParamCount() == 2
                && m.getParamTypeNames().get(1).equals(colorProvider)
                && m.getReturnTypeName().equals(m.getParamTypeNames().get(0))));
        String glanceModifier = apply.getReturnTypeName();
        MethodData container = one("widget container", apply.getCallers().stream()
            .filter(m -> params(m, glanceModifier) && m.getReturnTypeName().equals(glanceModifier)));
        FieldData bg = one("widget background color", fields(container)
            .filter(f -> Modifier.isStatic(f.getModifiers()) && f.getTypeName().equals(colorProvider)));
        result.setProperty("widgetBgClass", bg.getClassName());
        result.setProperty("widgetBgField", bg.getName());
        List<MethodData> callers = Stream.concat(
            apply.getCallers().stream(),
            container.getCallers().stream()).distinct().collect(Collectors.toList());
        for (int i = 0; i < callers.size(); i++) result.setProperty("widgetBgCaller" + i, callers.get(i).getDescriptor());

        MethodData dayNightStr = one("day night color", find(MethodMatcher.create().name("toString")
            .usingStrings("DayNightColorProvider(day=")));
        ClassData dayNight = dayNightStr.getDeclaredClass();
        method("widgetDayNightCtor", dayNight.getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && params(m, "long", "long")));
        List<FieldData> stored = fields(dayNightStr)
            .filter(f -> f.getClassName().equals(dayNight.getName()) && f.getTypeName().equals("long"))
            .collect(Collectors.toList());
        if (stored.size() != 2) throw new IllegalStateException("day night color fields");
        result.setProperty("widgetBgDay", stored.get(0).getName());
        result.setProperty("widgetBgNight", stored.get(1).getName());
    }

    private void ask() {
        MethodData row = method("row", lambda(3, "$avatar", "$maxNameWidth", "$name"));
        FieldData color = one("button color", fields(row).filter(f -> Modifier.isStatic(f.getModifiers()))
            .filter(f -> f.getDeclaredClass().getMethods().stream().filter(m -> m.getName().equals("<clinit>"))
                .anyMatch(m -> m.getInvokes().stream().anyMatch(i -> i.getName().equals("<init>") && params(i, "long", "long")))));
        result.setProperty("components", color.getClassName());
        result.setProperty("color", color.getName());
    }

    private void reset() {
        String repo = "com.facebook.aura.subscription.repo.";
        result.setProperty("viewerSerializer", named(repo + "ViewerSubscriptionResponseJson$$serializer").getName());
        result.setProperty("changeSerializer", named(repo + "ViewerChangeResponseJson$$serializer").getName());
        method("decode", named("com.facebook.aura.network.http.HatchHttpApi").getMethods().stream()
            .filter(m -> m.getUsingStrings().contains(" decode failed"))
            .flatMap(m -> m.getInvokes().stream())
            .filter(m -> m.getParamCount() == 2 && m.getParamTypeNames().get(0).equals("java.lang.String")
                && m.getReturnTypeName().equals("java.lang.Object")));
    }

    private void session() {
        ClassData root = one("root", dex.findClass(FindClass.create().matcher(ClassMatcher.create()
            .addField(FieldMatcher.create().name("$statusPillMetrics"))
            .addField(FieldMatcher.create().name("$session")))).stream());
        MethodData ctor = method("root", root.getMethods().stream().filter(m -> m.getName().equals("<init>")));
        for (String key : new String[]{"session", "statusPillMetrics"}) {
            String type = one(key, root.getFields().stream().filter(f -> f.getName().equals("$" + key))).getTypeName();
            result.setProperty(key, type);
            List<String> args = ctor.getParamTypeNames();
            if (args.indexOf(type) < 0 || args.indexOf(type) != args.lastIndexOf(type)) throw new IllegalStateException(key);
            result.setProperty(key + "Index", String.valueOf(args.indexOf(type)));
        }
    }

    private void nav() {
        ClassData nav = method("nav", find(MethodMatcher.create().name("<init>")
            .paramTypes("androidx.navigation3.runtime.NavBackStack"))
            .filter(c -> c.getDeclaredClass().getMethods().stream().anyMatch(m -> m.getUsingStrings().stream()
                .anyMatch(s -> s.contains("com.facebook.aura.navigation.AuraTabRootNavKey"))))).getDeclaredClass();
        MethodData current = method("current", nav.getMethods().stream().filter(m -> params(m, "boolean")
            && m.getInvokes().stream().anyMatch(i -> i.getName().equals("listIterator"))));
        method("navigate", nav.getMethods().stream().filter(m -> params(m, "boolean", current.getReturnTypeName())
            && m.getReturnTypeName().equals("void")));
    }

    private void usage() {
        String metrics = result.getProperty("statusPillMetrics");
        String rect = one("rectangle", find(MethodMatcher.create().name("toString").usingStrings("Rect.fromLTRB("))
            .filter(m -> m.getUsingStrings().contains("Rect.fromLTRB("))).getClassName();
        MethodData bounds = one("avatar bounds", find(MethodMatcher.create().returnType("boolean")
            .paramTypes(metrics, null)).filter(m -> m.getClassName().equals(m.getParamTypeNames().get(1))
                && m.getInvokes().stream().anyMatch(i -> i.getReturnTypeName().equals(rect))
                && fields(m).filter(f -> f.getClassName().equals(metrics) && f.getTypeName().equals(STATE)).count() == 2));
        // The geometry check reads the avatar rectangle before the pill rectangle.
        List<FieldData> rects = fields(bounds).filter(f -> f.getClassName().equals(metrics)
            && f.getTypeName().equals(STATE)).collect(Collectors.toList());
        result.setProperty("bounds", rects.get(0).getName());
        result.setProperty("pillBounds", rects.get(1).getName());

        List<MethodData> repo = named(REPO).getMethods();
        method("instance", repo.stream().filter(m -> m.getReturnTypeName().equals(REPO)
            && params(m, result.getProperty("session"))));
        method("apply", repo.stream().filter(m -> m.getParamCount() == 2 && m.getParamTypeNames().get(0).equals(REPO)
            && m.getReturnTypeName().equals("void") && m.getInvokes().stream()
                .anyMatch(i -> i.getClassName().equals("java.util.concurrent.atomic.AtomicReference"))));
        method("refresh", repo.stream().filter(m -> params(m) && m.getReturnTypeName().equals("void")
            && m.getInvokes().stream().anyMatch(i -> i.getReturnTypeName().equals("boolean") && i.getParamCount() == 3)));
        MethodData details = method("details", repo.stream().filter(m -> params(m)
            && !m.getReturnTypeName().equals("void") && m.getInvokes().stream().anyMatch(i -> i.getName().equals("getValue"))));
        String type = details.getReturnTypeName();
        MethodData init = one("details constructor", details.getReturnType().getMethods().stream()
            .filter(m -> m.getName().equals("<init>")));
        // Constructor stores monthly usage before purchased usage.
        List<FieldData> stored = fields(init).filter(f -> f.getClassName().equals(type)).collect(Collectors.toList());
        List<FieldData> percents = stored.stream().filter(f -> f.getTypeName().equals("java.lang.Integer"))
            .collect(Collectors.toList());
        if (percents.size() != 2) throw new IllegalStateException("usage percentages");
        result.setProperty("week", percents.get(0).getName());
        result.setProperty("extra", percents.get(1).getName());
        // The top-up label and value precede the only primitive long (balance).
        List<FieldData> balances = stored.stream().filter(f -> f.getTypeName().equals("long")).collect(Collectors.toList());
        if (balances.size() == 1) {
            result.setProperty("balance", balances.get(0).getName());
            int i = stored.indexOf(balances.get(0));
            if (i >= 2 && stored.get(i - 2).getTypeName().equals("java.lang.String")
                && stored.get(i - 1).getTypeName().equals("java.lang.String")) {
                result.setProperty("tokenLabel", stored.get(i - 1).getName());
            }
        }

        String key = "com.facebook.aura.navigation.key.";
        named("com.facebook.aura.main.AuraMainActivity");
        named(key + "ConversationTabScreenKey");
        named(key + "ConversationScreenKey");
        String page = key + "AuraSubscriptionPage";
        one("usage page", named(page + "$Usage").getFields().stream().filter(f -> f.getName().equals("INSTANCE")));
        method("sheet", named(key + "AuraSubscriptionSheetKey").getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && params(m, page, ENTRY, "java.lang.String")));
        MethodData entries = one("entry points", named(ENTRY).getMethods().stream()
            .filter(m -> m.getName().equals("<clinit>")));
        // Some enum values have no field. Follow the CHAT string to its sput-object.
        List<String> strings = entries.getUsingStrings();
        List<UsingFieldData> uses = entries.getUsingFields();
        List<String> chat = new ArrayList<>();
        int string = -1, field = -1;
        for (String op : entries.getOpNames()) {
            if (op.startsWith("const-string")) string++;
            if (op.startsWith("sput") || op.startsWith("sget") || op.startsWith("iput") || op.startsWith("iget")) field++;
            if (op.equals("sput-object") && string >= 0 && strings.get(string).equals("CHAT")) {
                FieldData f = uses.get(field).getField();
                if (f.getTypeName().equals(ENTRY)) chat.add(f.getName());
            }
        }
        result.setProperty("chatEntry", one("CHAT", chat.stream()));
    }

    static final String STATUS_LINK = "hatch-status-sheet-upgrade-link";

    private MethodData headerProvider(String key, String tag) {
        return method(key, find(MethodMatcher.create().usingStrings(tag))
            .filter(m -> m.getParamCount() == 2 && m.getDescriptor().contains(")L")));
    }

    private void chatText() {
        String obj = "java.lang.Object";
        for (String key : new String[]{"chatList", "chatInput"}) {
            boolean list = key.equals("chatList");
            ClassMatcher scope = ClassMatcher.create()
                .addField(FieldMatcher.create().name(list ? "$messageSlots" : "$composerHintText"))
                .addField(FieldMatcher.create().name(list ? "$onFirstConversationContentDrawn" : "$replyPreviewText"));
            method(key, find(MethodMatcher.create().declaredClass(scope).name("invoke").paramTypes(obj, obj)));
        }

        MethodData item = one("message item", find(MethodMatcher.create().name("invoke").usingStrings("hatch-message-", "ConversationReplyContentRenderers")));
        String composer = one("composer", one("composer impl", find(MethodMatcher.create().usingStrings("Start/end imbalance")))
            .getDeclaredClass().getInterfaces().stream()).getName();
        MethodData consume = method("chatConsume", item.getInvokes().stream()
            .filter(m -> m.getClassName().equals(composer) && m.getParamCount() == 1 && m.getReturnTypeName().equals(obj)));
        String local = consume.getParamTypeNames().get(0);
        FieldData density = one("LocalDensity", fields(item).filter(f -> Modifier.isStatic(f.getModifiers()))
            .filter(f -> f.getDescriptor().endsWith(";") && !f.getTypeName().startsWith("java.")
                && f.getType().getSuperClass() != null && f.getType().getSuperClass().getName().equals(local)));
        result.setProperty("chatLocals", density.getClassName());
        result.setProperty("chatDensity", density.getName());
        String content = one("content", dex.getMethodData(result.getProperty("chatList")).getDeclaredClass()
            .getInterfaces().stream()).getName();
        MethodData provides = method("chatProvides", density.getType().getMethods().stream()
            .filter(m -> params(m, obj) && !m.getReturnTypeName().equals("void")));
        method("chatProvider", find(MethodMatcher.create().returnType("void")
            .paramTypes(composer, provides.getReturnTypeName(), content, "int")));

        ClassData impl = one("DensityImpl", find(MethodMatcher.create().name("toString")
            .usingStrings("DensityImpl(density="))).getDeclaredClass();
        method("chatDensityCtor", impl.getMethods().stream().filter(m -> m.getName().equals("<init>") && params(m, "float", "float")));
        ClassData dp = one("Density", impl.getInterfaces().stream());
        ClassData sp = one("FontScaling", dp.getInterfaces().stream());
        method("chatDp", dp.getMethods().stream().filter(m -> params(m) && m.getReturnTypeName().equals("float")));
        method("chatSp", sp.getMethods().stream().filter(m -> params(m) && m.getReturnTypeName().equals("float")));
    }

    private void materialColors() {
        MethodData mapping = one("chat theme mapping", named("com.facebook.aura.identity.provider.HatchChatThemesResponseJson")
            .getMethods().stream().filter(m -> fields(m).anyMatch(f -> f.getClassName().endsWith(".HatchChatThemeOptionJson"))));
        MethodData theme = method("chatTheme", mapping.getInvokes().stream()
            .filter(m -> m.getDescriptor().contains("-><init>(JJJJJJJJJJJL") && m.getParamCount() == 16));
        result.setProperty("chatCustom", one("custom theme", fields(mapping).filter(f -> Modifier.isStatic(f.getModifiers())
            && f.getTypeName().equals(theme.getParamTypeNames().get(11)))).getName());
        result.setProperty("chatUnspecified", one("unspecified color", fields(mapping).filter(f -> Modifier.isStatic(f.getModifiers())
            && f.getClassName().equals(theme.getParamTypeNames().get(12)) && f.getTypeName().equals("long"))).getName());
        MethodData content = method("chatContent", find(MethodMatcher.create().usingStrings("conversation", "primary_session_id"))
            .filter(m -> m.getParamTypeNames().contains("com.facebook.aura.conversation.viewmodel.HatchConversationViewModel"))
            .filter(m -> fields(m).anyMatch(f -> f.getTypeName().equals(theme.getClassName()))));
        ClassData screen = one("chat screen", lambda(2, "$loadedSideChatInfo$delegate", "$viewModel")).getDeclaredClass();
        String state = one("chat state", screen.getFields().stream().filter(f -> f.getName().equals("$uiState$delegate"))).getTypeName();
        MethodData collect = method("chatCollect", content.getInvokes().stream().filter(m -> m.getReturnTypeName().equals(state)
            && m.getParamCount() == 6 && m.getParamTypeNames().get(0).equals(content.getParamTypeNames().get(0))));
        method("assistContent", lambda(4, "$overlayViewModel", "$screenCapture")
            .filter(m -> m.getInvokes().contains(collect)));
        method("transcriptContent", collect.getCallers().stream().filter(m -> m.getParamTypeNames()
            .contains("com.facebook.aura.partners.voice.calltranscript.keys.VoiceCallTranscriptScreenKey")));

        FieldData selected = one("selected theme", fields(content).filter(f -> f.getTypeName().equals(theme.getClassName())));
        FieldData background = one("chat background", fields(content).filter(f -> f.getTypeName().equals("long")
            && !Modifier.isStatic(f.getModifiers()) && !f.getClassName().equals(theme.getClassName())));
        FieldData local = one("local colors", fields(content).filter(f -> Modifier.isStatic(f.getModifiers())
            && f.getDeclaredClass().getFields().stream().anyMatch(c -> c.getTypeName().equals(background.getClassName()))));
        result.setProperty("chatColorLocals", local.getClassName());
        result.setProperty("chatColorLocal", local.getName());
        method("materialProvides", find(MethodMatcher.create().paramTypes("java.lang.Object")
            .declaredClass(ClassMatcher.create().superClass(local.getTypeName()).methodCount(1))));
        MethodData defaults = one("theme defaults", local.getReaders().stream()
            .filter(m -> m.getParamTypeNames().contains(background.getClassName()))
            .flatMap(m -> m.getDeclaredClass().getMethods().stream()).filter(m -> m.getName().equals("<clinit>")));
        List<String> palettes = fields(defaults).filter(f -> f.getClassName().equals(local.getClassName())
            && f.getTypeName().equals(background.getClassName())).map(FieldData::getName).collect(Collectors.toList());
        if (palettes.size() != 2) throw new IllegalStateException("theme palettes");
        result.setProperty("materialPalettes", String.join(",", palettes));

        List<FieldData> stateFields = copyFields("chatState", selected.getDeclaredClass());
        result.setProperty("chatStateIndex", String.valueOf(stateFields.indexOf(selected)));
        List<FieldData> palette = copyFields("chatPalette", background.getDeclaredClass());
        if (!palette.get(1).equals(background)) throw new IllegalStateException("palette background");
        palette.stream().filter(f -> f.getDescriptor().endsWith(";")).map(FieldData::getType).distinct()
            .forEach(type -> copyFields("palette." + type.getName(), type));

        group("materialButtons", () -> materialButtons(palette, content.getParamTypeNames().get(0), theme.getParamTypeNames().get(12)));
        group("materialPicker", () -> materialPicker(collect, content.getParamTypeNames().get(1), theme.getClassName()));
    }

    private void materialPicker(MethodData collect, String modifier, String theme) {
        String composer = collect.getParamTypeNames().get(0);
        MethodData row = method("pickerRow", lambda(2, "$selectedThemeId", "$themeOptions", "$onSelect")
            .flatMap(m -> m.getInvokes().stream()).filter(m -> m.getParamCount() == 7
                && m.getParamTypeNames().get(4).equals(FUNCTION)));
        MethodData content = method("pickerContent", row.getDeclaredClass().getMethods().stream()
            .filter(m -> params(m, composer, "int") && m.getInvokes().contains(collect)
                && m.getInvokes().stream().anyMatch(i -> i.getReturnTypeName().equals(theme))));
        ClassData state = one("theme options", fields(content).filter(f -> f.getTypeName().equals("java.util.List")))
            .getDeclaredClass();
        copyFields("pickerState", state);
        method("pickerOption", fields(row).filter(f -> f.getTypeName().equals(theme))
            .flatMap(f -> f.getDeclaredClass().getMethods().stream())
            .filter(m -> m.getName().equals("<init>") && params(m, "java.lang.String", "java.lang.String", theme)));
        MethodData swatch = method("pickerSwatch", row.getInvokes().stream()
            .filter(m -> params(m, composer, "java.lang.String", "kotlin.jvm.functions.Function0", "int", "long", "boolean")));
        method("pickerFill", swatch.getInvokes().stream()
            .filter(m -> params(m, composer, modifier, "long") && m.getReturnTypeName().equals("void")));
    }

    private void materialSearch() {
        MethodData bar = one("search bottom bar", find(MethodMatcher.create().usingStrings("hatch-side-panel-settings-button")));
        MethodData search = one("search field", bar.getInvokes().stream().filter(m -> m.getDescriptor().endsWith("IIIJZZZ)V")));
        method("searchPill", search.getInvokes().stream().filter(m -> m.getClassName().equals(search.getClassName())
            && m.getParamCount() == 9 && m.getDescriptor().endsWith("IIJZ)V")));
        result.setProperty("searchFill", one("search fill", fields(search).filter(f -> f.getClassName().equals(search.getClassName())
            && f.getTypeName().equals("long"))).getName());
    }

    private void materialButtons(List<FieldData> palette, String composer, String color) {
        MethodData elevated = method("elevatedColors", palette.get(3).getReaders().stream()
            .filter(m -> params(m, composer) && fields(m).anyMatch(palette.get(34)::equals)));
        method("buttonColors", elevated.getInvokes().stream().filter(m -> m.getName().equals("<init>")
            && params(m, "long", "long") && m.getClassName().equals(elevated.getReturnTypeName())));
        MethodData icon = method("iconSurface", elevated.getCallers().stream().filter(m -> m.getParamCount() > 3
            && m.getParamTypeNames().get(3).equals(color)));
        result.setProperty("iconColor", one("icon color", fields(icon).filter(f -> f.getClassName().equals(color)
            && !Modifier.isStatic(f.getModifiers()) && f.getTypeName().equals("long"))).getName());
        MethodData header = one("header buttons", find(MethodMatcher.create().usingStrings("headerPillOrder")));
        method("elevatedPill", elevated.getCallers().stream().filter(header.getInvokes()::contains));
        result.setProperty("headerIcons", one("header icons", lambda(3, "$iconButtons", "$singleButtonTint")).getClassName());
        ClassData wrapper = one("header lambda", header.getInvokes().stream()
            .filter(m -> params(m, composer, "java.lang.Object", "int"))).getReturnType();
        result.setProperty("headerLambda", wrapper.getName());
        result.setProperty("headerBlock", one("header block", wrapper.getFields().stream()
            .filter(f -> f.getTypeName().equals("java.lang.Object"))).getName());
        method("linkButton", find(MethodMatcher.create().usingStrings("AuraIconButton")).filter(m -> m.getParamCount() == 18
            && m.getParamTypeNames().get(1).equals(composer) && m.getParamTypeNames().get(3).equals(color)
            && m.getParamTypeNames().get(4).equals(color)));
    }

    // The switch and date picker have Kotlin default argument masks after their color fields.
    private List<FieldData> copyFields(String key, ClassData type) {
        MethodData ctor = method(key, type.getMethods().stream().filter(m -> m.getName().equals("<init>") && m.getParamCount() > 0));
        List<FieldData> args = fields(ctor).filter(f -> f.getClassName().equals(type.getName())).collect(Collectors.toList());
        List<String> params = ctor.getParamTypeNames();
        int count = args.size();
        if (params.size() == count + 2 && params.get(count).equals("int")) params = params.subList(0, count);
        if (!args.stream().map(FieldData::getTypeName).collect(Collectors.toList()).equals(params))
            throw new IllegalStateException(key + " fields");
        result.setProperty(key + "Fields", args.stream().map(FieldData::getName).collect(Collectors.joining(",")));
        return args;
    }

    private void tabs() {
        MethodData ctor = method("tabLayout", find(MethodMatcher.create().name("<init>")
            .paramTypes("float", "float", "float", "float", "boolean", "boolean", "boolean", "boolean"))
            .filter(m -> tabLayouts(m).findAny().isPresent()));
        MethodData layout = one("tab layout", tabLayouts(ctor));
        // The first flag read after construction selects the zero-height branch.
        FieldData hidden = fields(layout).filter(f -> f.getClassName().equals(ctor.getClassName())
            && f.getTypeName().equals("boolean")).findFirst().get();
        int index = fields(ctor).filter(f -> f.getClassName().equals(ctor.getClassName()))
            .collect(Collectors.toList()).indexOf(hidden);
        if (index < 4) throw new IllegalStateException("tab visibility");
        result.setProperty("hideTabsIndex", String.valueOf(index));
    }

    private static Stream<MethodData> tabLayouts(MethodData ctor) {
        return ctor.getCallers().stream()
            .filter(m -> m.getParamTypeNames().contains("com.facebook.aura.navigation.AuraTabRootNavKey"));
    }

    private void tabBar() {
        MethodData bar = method("tabBar", find(MethodMatcher.create().usingStrings("hatch-fixed-nav-bar"))
            .filter(m -> m.getParamTypeNames().contains("com.facebook.aura.navigation.AuraTabRootNavKey")));
        MethodData provider = method("tabProvider", bar.getInvokes().stream().filter(m -> m.getParamCount() == 4
            && m.getParamTypeNames().subList(1, 4).equals(Arrays.asList("int", "int", "boolean"))));
        String type = provider.getReturnTypeName();
        MethodData ctor = method("tabList", named(type).getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 4));
        String list = ctor.getParamTypeNames().get(0);
        method("tabImmutable", ctor.getInvokes().stream()
            .filter(m -> params(m, "java.lang.Iterable") && m.getReturnTypeName().equals(list)));
        // The constructor stores the full list, two numbers and a flag, then the visible part of the list.
        List<FieldData> stored = fields(ctor).filter(f -> f.getClassName().equals(type)).collect(Collectors.toList());
        List<String> types = stored.stream().map(FieldData::getTypeName).collect(Collectors.toList());
        if (!types.equals(Arrays.asList(list, "int", "int", "boolean", list))) throw new IllegalStateException("tab list");
        result.setProperty("tabLimit", stored.get(2).getName());
        result.setProperty("tabVisible", stored.get(4).getName());
    }

    private Stream<MethodData> logging(String message, int params) {
        return find(MethodMatcher.create().usingStrings(message).returnType("java.lang.Object").paramCount(params));
    }

    private void panel() {
        ClassData dock = one("dock", dex.findClass(FindClass.create().matcher(ClassMatcher.create()
            .addField(FieldMatcher.create().name("docksBesidePages")))).stream());
        MethodData ctor = method("panel", find(MethodMatcher.create().name("<init>").paramTypes(dock.getName())));
        String panel = ctor.getClassName();
        // The constructor writes the set of requests to hide the button, then the states the button reads in this order.
        List<String> written = panelFields(ctor, panel);
        MethodData button = method("menuButton", one("panel dock", named(panel).getFields().stream()
            .filter(f -> f.getName().equals(written.get(2)))).getReaders().stream()
            .filter(m -> m.getParamCount() == 4 && m.getParamTypeNames().subList(2, 4).equals(Arrays.asList("int", "int"))
                && fields(m).anyMatch(f -> f.getName().equals("docksBesidePages"))));
        List<String> read = panelFields(button, panel);
        if (!written.subList(1, 4).equals(Arrays.asList(read.get(1), read.get(0), read.get(2)))) throw new IllegalStateException("panel state");
        String[] keys = {"panelRequests", "panelHidden", "panelDock", "panelCollapsed"};
        for (int i = 0; i < keys.length; i++) result.setProperty(keys[i], written.get(i));

        MethodData handler = method("panelHandler", named("com.facebook.aura.navigation.SidePanelOpenGestureKt$hatchSidePanelOpenGesture$1")
            .getMethods().stream().filter(m -> m.getName().equals("<init>")));
        MethodData gesture = method("panelGesture", handler.getCallers().stream());
        method("panelInput", gesture.getInvokes().stream().filter(m -> m.getParamCount() == 3
            && m.getReturnTypeName().equals(gesture.getReturnTypeName())));
        // Only the toggle calls the other method that takes the panel's content.
        String content = gesture.getParamTypeNames().get(2);
        method("panelToggle", named(panel).getMethods().stream().filter(m -> params(m, content)
            && m.getInvokes().stream().anyMatch(i -> i.getClassName().equals(panel) && params(i, content))));
    }

    private static List<String> panelFields(MethodData m, String panel) {
        return fields(m).filter(f -> f.getClassName().equals(panel)).map(FieldData::getName).distinct().collect(Collectors.toList());
    }

    private void rail() {
        method("rail", find(MethodMatcher.create().usingStrings("hatch-tab-rail"))
            .filter(m -> m.getParamCount() == 4));
        method("dockLayout", find(MethodMatcher.create().name("<init>")
            .paramTypes("boolean", "float", "float", "float", "float", "float", "float")));
    }

    private void avatarSize() {
        method("headerEffect", find(MethodMatcher.create().name("invoke").paramCount(0).declaredClass(ClassMatcher.create()
            .addField(FieldMatcher.create().name("$canProvideAvatar"))
            .addField(FieldMatcher.create().name("$reportsPillBottom")))));
        String session = result.getProperty("session");
        MethodData holder = one("avatar size", find(MethodMatcher.create().name("<init>").paramTypes(session).usingStrings("avatar_size")));
        method("userPrefs", holder.getInvokes().stream().filter(m -> params(m, session)
            && holder.getInvokes().stream().anyMatch(i -> i.getName().equals("getString") && i.getClassName().equals(m.getReturnTypeName()))));
    }

    private void composePref() {
        String obj = "java.lang.Object";
        ClassData policy = one("policy", find(MethodMatcher.create().name("toString")
            .usingStrings("StructuralEqualityPolicy"))).getDeclaredClass();
        result.setProperty("prefPolicy", policy.getName());
        result.setProperty("prefPolicyField", one("policy instance", policy.getFields().stream()
            .filter(f -> f.getTypeName().equals(policy.getName()))).getName());
        method("prefState", named("androidx.compose.runtime.ParcelableSnapshotMutableState").getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 2));
        method("prefSet", named(STATE).getMethods().stream().filter(m -> params(m, obj) && m.getReturnTypeName().equals("void")));
    }

    private void pillLayer() {
        MethodData host = method("pillHost", dex.getMethodData(result.getProperty("pillText")).getDeclaredClass().getMethods().stream()
            .filter(m -> m.getName().equals("invoke")));
        String element = one("zIndex element", find(MethodMatcher.create().name("toString").usingStrings("ZIndexElement(zIndex="))).getClassName();
        method("zIndex", host.getInvokes().stream().filter(m -> m.getParamCount() == 2 && m.getParamTypeNames().get(1).equals("float")
            && m.getInvokes().stream().anyMatch(i -> i.getClassName().equals(element) && i.getName().equals("<init>"))));
    }

    private void pillSurface() {
        MethodData surface = method("pillSurface", find(MethodMatcher.create().returnType("void").usingStrings("hatch-status-pill"))
            .filter(m -> m.getUsingStrings().contains("hatch-status-pill")
                && Collections.frequency(m.getParamTypeNames(), "kotlin.jvm.functions.Function0") == 2));
        String modifier = surface.getParamTypeNames().get(1);
        method("pillShadow", surface.getInvokes().stream().filter(Targets::shadow));
        method("pillBackground", surface.getInvokes().stream().filter(m -> m.getReturnTypeName().equals(modifier)
            && m.getParamCount() == 3 && m.getParamTypeNames().get(0).equals(modifier) && m.getParamTypeNames().get(2).equals("long")));
    }

    private static boolean shadow(MethodData m) {
        return m.getParamCount() == 6 && m.getParamTypeNames().get(0).equals(m.getReturnTypeName())
            && m.getParamTypeNames().subList(2, 6).equals(Arrays.asList("float", "int", "long", "long"));
    }

    private void pillText() {
        MethodData host = one("pill visibility", lambda(2, "$isPillHidden$delegate"));
        MethodData ctor = method("pillText", host.getDeclaredClass().getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 16));
        List<String> names = fields(ctor).map(FieldData::getName).collect(Collectors.toList());
        if (!names.get(8).equals("$isPillHidden$delegate") || !names.get(15).equals("$headerState$delegate")
            || !ctor.getParamTypeNames().get(8).equals(ctor.getParamTypeNames().get(15)))
            throw new IllegalStateException("pill delegates");

        MethodData rows = method("pillRows", lambda(4, "$hiddenPillNameRowHeight", "$pillTitle"));
        MethodData title = method("pillTitle", rows.getDeclaredClass().getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 7
                && m.getParamTypeNames().subList(2, 5).equals(Arrays.asList("boolean", "float", "java.lang.String"))));
        String state = title.getParamTypeNames().get(6);
        result.setProperty("rowState", one("pill row state", fields(rows)
            .filter(f -> f.getClassName().equals(rows.getClassName()) && f.getTypeName().equals(state))).getName());
        MethodData model = one("header state", named(state).getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 9
                && m.getParamTypeNames().get(1).equals("java.lang.Integer")
                && m.getParamTypeNames().get(2).equals("java.lang.String")
                && enumHas(m.getParamTypeNames().get(0), "NEEDS_APPROVAL")));
        List<FieldData> stored = fields(model).filter(f -> f.getClassName().equals(state)).collect(Collectors.toList());
        result.setProperty("pillStatus", stored.get(0).getName());
        result.setProperty("subtitleRes", stored.get(1).getName());
        result.setProperty("subtitleText", stored.get(2).getName());
    }

    private void drawerEntry() {
        MethodData slot = method("drawerSlot", lambda(2, "$showActions", "$visitId"));
        MethodData action = method("drawerAction", slot.getInvokes().stream()
            .filter(m -> m.getParamCount() == 4 && m.getParamTypeNames().get(2).equals("java.lang.String")));
        String composer = action.getParamTypeNames().get(0);
        String modifier = action.getParamTypeNames().get(1);
        method("drawerPadding", slot.getInvokes().stream().filter(m -> params(m, modifier, "float")
            && m.getReturnTypeName().equals(modifier)));
        result.setProperty("emptyModifier", one("modifier", fields(slot)
            .filter(f -> f.getClassName().equals(modifier))).getName());
        // AndroidView passes everything on to its overload with two more callbacks.
        method("androidView", find(MethodMatcher.create().paramTypes(composer, modifier, FUNCTION, FUNCTION, "int", "int"))
            .filter(m -> m.getInvokes().stream()
                .anyMatch(i -> params(i, composer, modifier, FUNCTION, FUNCTION, FUNCTION, FUNCTION, "int", "int"))));
    }

    private void agentFiles() {
        String text = "java.lang.String";
        String function = "kotlin.jvm.functions.Function0";
        MethodData page = method("filesPage", find(MethodMatcher.create().name("invoke").paramCount(3)
            .declaredClass(ClassMatcher.create().addField(FieldMatcher.create().name("$onOpenFile"))
                .addField(FieldMatcher.create().name("$memoryModifiedDate")))));
        MethodData card = method("filesCard", page.getInvokes().stream().filter(m -> m.getParamCount() == 10
            && m.getParamTypeNames().subList(3, 7).equals(Arrays.asList(text, text, text, function))));
        String composer = card.getParamTypeNames().get(0);
        String modifier = card.getParamTypeNames().get(1);
        String painter = card.getParamTypeNames().get(2);
        method("filesButton", page.getInvokes().stream()
            .filter(m -> params(m, composer, modifier, painter, text, function, "int", "int")));
        method("filesSpacer", page.getInvokes().stream()
            .filter(m -> params(m, composer, modifier, "float") && m.getReturnTypeName().equals("void")));
        method("filesInset", page.getInvokes().stream()
            .filter(m -> params(m, composer) && m.getReturnTypeName().equals("float")));
        method("filesWeight", page.getInvokes().stream()
            .filter(m -> params(m, modifier, "float", "boolean") && m.getReturnTypeName().equals(modifier)));
        result.setProperty("filesModifier", one("modifier", fields(page)
            .filter(f -> f.getClassName().equals(modifier))).getName());

        MethodData brush = method("filesBrush", page.getDeclaredClass().getMethods().stream()
            .filter(m -> m.getParamCount() == 3 && m.getParamTypeNames().get(2).equals("float")
                && m.getReturnTypeName().equals(card.getParamTypeNames().get(7))));
        method("filesRange", page.getInvokes().stream().filter(m -> m.getName().equals("<init>") && params(m, "float", "float")
            && implementing(m.getDeclaredClass(), brush.getParamTypeNames().get(0))));

        MethodData flow = method("filesFlow", find(MethodMatcher.create().returnType("void")
            .paramTypes(null, null, composer, null, modifier, null, "int", "int", "int", "int")));
        ClassData arrangement = one("arrangement", fields(flow)
            .filter(f -> f.getTypeName().equals(flow.getParamTypeNames().get(0))).map(FieldData::getDeclaredClass));
        method("filesSpacing", arrangement.getMethods().stream().filter(m -> params(m, "float")));

        MethodData bitmapPainter = method("filesPainter", one("bitmap painter", find(MethodMatcher.create().name("toString")
            .usingStrings("BitmapPainter(image="))).getDeclaredClass().getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 1));
        method("filesImage", find(MethodMatcher.create().name("<init>").paramTypes("android.graphics.Bitmap"))
            .filter(m -> implementing(m.getDeclaredClass(), bitmapPainter.getParamTypeNames().get(0))));

        ClassData model = named("com.facebook.aura.status.viewmodel.IdentityViewModel");
        method("filesLoad", model.getMethods().stream().filter(m -> !m.getName().startsWith("<")
            && m.getParamCount() == 0 && m.getReturnTypeName().equals("void")));
        String session = result.getProperty("session");
        result.setProperty("filesSession", one("session", model.getFields().stream()
            .filter(f -> f.getTypeName().equals(session))).getName());
        MethodData dates = one("file dates", model.getMethods().stream()
            .filter(m -> m.getUsingStrings().containsAll(Arrays.asList("SOUL.md", "MEMORY.md"))));
        MethodData stat = method("filesStat", dates.getInvokes().stream()
            .filter(m -> m.getClassName().equals("com.facebook.aura.gateway.HatchFileOperations") && m.getParamCount() == 3));
        result.setProperty("filesInstance", one("file operations", stat.getDeclaredClass().getFields().stream()
            .filter(f -> f.getTypeName().equals(stat.getClassName()))).getName());
        FieldData info = one("file info", fields(dates).filter(f -> fields(dates)
            .anyMatch(d -> d.getClassName().equals(f.getTypeName()) && d.getTypeName().equals(text))));
        result.setProperty("filesResult", info.getClassName());
        result.setProperty("filesInfo", info.getName());
        result.setProperty("filesModified", one("modified date", fields(dates)
            .filter(d -> d.getClassName().equals(info.getTypeName()) && d.getTypeName().equals(text))).getName());
        ClassData context = one("coroutine context", find(MethodMatcher.create().name("toString")
            .usingStrings("EmptyCoroutineContext"))).getDeclaredClass();
        result.setProperty("filesContext", context.getName());
        result.setProperty("filesContextField", one("context instance", context.getFields().stream()
            .filter(f -> f.getTypeName().equals(context.getName()))).getName());

        MethodData push = method("filesPush", find(MethodMatcher.create().paramCount(0)
            .returnType("com.facebook.aura.navigation.AuraTabRootNavKey").modifiers(Modifier.ABSTRACT))
            .flatMap(m -> m.getDeclaredClass().getMethods().stream())
            .filter(m -> m.getParamCount() == 2 && m.getParamTypeNames().get(0).equals("boolean")
                && m.getReturnTypeName().equals("void")));
        method("filesNavigator", find(MethodMatcher.create().paramTypes(composer).returnType(push.getClassName())));
    }

    private void networkChats() {
        String pairs = "com.facebook.aura.pairs.";
        String history = "com.facebook.aura.navigation.key.PairsHistoryScreenKey";
        String text = "java.lang.String", obj = "java.lang.Object", action = "kotlin.jvm.functions.Function0";
        MethodData item = method("ncItem", lambda(5, "$tabCount", "$items", "$tabsProgress$delegate",
            "$onDismissRequest", "$openPanelKey", "$userSession", "$navigator"));
        MethodData row = method("ncRow0", lambda(2, "$label", "$iconUrl", "$isSavedSpace", "$moveActions", "$isSelected")
            .flatMap(m -> m.getInvokes().stream()).filter(m -> m.getParamCount() == 19));
        ClassData rows = row.getDeclaredClass();
        String composer = row.getParamTypeNames().get(0), modifier = row.getParamTypeNames().get(1);
        method("ncHeader", rows.getMethods().stream().filter(m -> params(m, composer, modifier, text, action, "int", "int", "boolean")));
        MethodData divider = method("ncDivider", rows.getMethods().stream()
            .filter(m -> params(m, composer, modifier, "int", "int", "boolean")));
        MethodData decoration = method("ncDecoration0", divider.getCallers().stream().filter(m -> params(m, obj, obj, obj, obj)));
        // Without groups, tabs beyond the reorderable ones follow with no divider.
        FieldData grouped = one("panel groups", fields(decoration).filter(f -> f.getTypeName().equals("boolean")));
        result.setProperty("ncLayout", grouped.getClassName());
        result.setProperty("ncGrouped", grouped.getName());
        method("ncColumn", named("com.facebook.aura.ui.ReorderableColumnKt").getMethods().stream()
            .filter(m -> m.getParamCount() == 23 && m.getParamTypeNames().get(0).equals(composer)));
        method("ncRemember", item.getInvokes().stream().filter(m -> m.getClassName().equals(composer)
            && params(m) && m.getReturnTypeName().equals(obj)));
        method("ncUpdate", item.getInvokes().stream().filter(m -> m.getClassName().equals(composer)
            && params(m, obj) && m.getReturnTypeName().equals("void")));

        MethodData toggle = dex.getMethodData(result.getProperty("panelToggle"));
        MethodData close = method("ncClose", toggle.getInvokes().stream()
            .filter(m -> m.getClassName().equals(toggle.getClassName()) && params(m)));
        MethodData reset = method("ncReset", toggle.getDeclaredClass().getMethods().stream()
            .filter(m -> params(m) && m.getReturnTypeName().equals("void") && !m.getName().equals("<init>") && !m.equals(close)
                && fields(m).anyMatch(f -> fields(close).anyMatch(f::equals))));
        List<MethodData> callers = Stream.concat(close.getCallers().stream(), reset.getCallers().stream())
            .distinct().collect(Collectors.toList());
        for (int i = 0; i < callers.size(); i++) result.setProperty("ncCloseCaller" + i, callers.get(i).getDescriptor());

        method("ncIcon", row.getInvokes().stream()
            .filter(m -> params(m, composer, modifier, text, text, "float", "float", "int", "int", "int", "long", "boolean")));
        method("ncSpace", row.getInvokes().stream().filter(m -> params(m, composer, modifier, "float")));
        method("ncChanged", item.getInvokes().stream().filter(m -> m.getClassName().equals(composer)
            && params(m, obj) && m.getReturnTypeName().equals("boolean")));
        result.setProperty("ncModifier", one("row modifier", fields(row).filter(f -> f.getClassName().equals(modifier))).getName());
        ClassData panel = one("side panel", find(MethodMatcher.create().usingStrings("hatch_threads_ACTIVE", "hatch_threads_ARCHIVED")))
            .getDeclaredClass();
        MethodData channels = one("channels", panel.getMethods().stream()
            .filter(m -> params(m, composer, modifier, text, FUNCTION, row.getParamTypeNames().get(10), "int", "int"))
            .filter(m -> m.getInvokes().stream().anyMatch(i -> i.getName().equals("isEmpty"))));
        method("ncStart", channels.getInvokes().stream().filter(m -> m.getClassName().equals(composer) && params(m, "int", obj)));
        method("ncEnd", channels.getInvokes().stream().filter(m -> m.getParamCount() == 2
            && m.getParamTypeNames().get(1).equals("boolean") && m.getReturnTypeName().equals("void")
            && m.getParamTypeNames().get(0).equals(m.getClassName())));

        ClassData model = named(pairs + "ConnectionsViewModel");
        MethodData keys = method("ncKeys", model.getMethods().stream().filter(m -> m.getParamCount() == 1
            && m.getInvokes().stream().anyMatch(i -> i.getClassName().equals(history) && i.getName().equals("<init>"))
            && m.getInvokes().stream().anyMatch(i -> i.getClassName().endsWith(".ConnectionsSheetSubject$Person"))));
        String person = keys.getParamTypeNames().get(0);
        MethodData ctor = one("connection", named(person).getMethods().stream().filter(m -> m.getName().equals("<init>")));
        List<FieldData> names = connectionStrings(ctor);
        result.setProperty("ncId", names.get(0).getName());
        result.setProperty("ncName", names.get(1).getName());
        result.setProperty("ncAgent", names.get(2).getName());
        result.setProperty("ncChat", names.get(3).getName());
        result.setProperty("ncActivity", one("last activity", fields(ctor).filter(f -> f.getTypeName().equals("java.lang.Long"))).getName());
        MethodData screen = one("history screen", find(MethodMatcher.create().usingStrings("pairs-history:", "pairs-history")));
        MethodData photo = method("ncPhoto", screen.getDeclaredClass().getMethods().stream()
            .filter(m -> fields(m).anyMatch(f -> f.getClassName().equals(person)))
            .flatMap(m -> m.getInvokes().stream()).filter(m -> params(m, composer, modifier, ctor.getParamTypeNames().get(5),
                "float", "int", "int", "long")));
        MethodData avatar = method("ncMuseAvatar", screen.getDeclaredClass().getMethods().stream()
            .filter(m -> params(m, composer, modifier, photo.getParamTypeNames().get(2), "float", "int", "int")));
        method("ncSquare", avatar.getInvokes().stream().filter(m -> params(m, modifier, "float")
            && m.getReturnTypeName().equals(modifier)));
        List<FieldData> images = fields(ctor).filter(f -> f.getTypeName().equals(photo.getParamTypeNames().get(2)))
            .collect(Collectors.toList());
        result.setProperty("ncImage", images.get(0).getName());
        result.setProperty("ncAvatar", images.get(1).getName());
        result.setProperty("ncHistory", one("history key", keys.getReturnType().getFields().stream()
            .filter(f -> f.getTypeName().equals(history))).getName());
        result.setProperty("ncSheet", one("sheet key", keys.getReturnType().getFields().stream()
            .filter(f -> !f.getTypeName().equals(person) && !f.getTypeName().equals(history))).getName());
        MethodData key = method("ncKey", named(history).getMethods().stream().filter(m -> m.getName().equals("<init>")
            && params(m, text, text, text, "boolean")));
        List<FieldData> ids = fields(key).filter(f -> f.getTypeName().equals(text)).collect(Collectors.toList());
        result.setProperty("ncMuse", ids.get(0).getName());
        result.setProperty("ncKeyChat", ids.get(1).getName());

        ClassData store = named(pairs + "ConnectionsTabStore");
        String session = result.getProperty("session");
        ClassData prefetch = named(pairs + "ConnectionsTabPrefetcher");
        MethodData fetch = method("ncFetch", prefetch.getMethods().stream().filter(m -> m.getParamCount() == 2
            && m.getParamTypeNames().get(0).equals(session)));
        result.setProperty("ncPrefetch", one("prefetcher", prefetch.getFields().stream()
            .filter(f -> f.getTypeName().equals(prefetch.getName()))).getName());
        method("ncAvailable", fetch.getInvokes().stream().filter(m -> params(m) && m.getReturnTypeName().equals("boolean")));
        method("ncActive", named("com.facebook.aura.auth.session.AuraSessionManagerImpl").getMethods().stream()
            .filter(m -> Modifier.isStatic(m.getModifiers()) && params(m) && m.getReturnTypeName().equals(session)));
        method("ncStore", fetch.getInvokes().stream().filter(m -> m.getReturnTypeName().equals(store.getName())));
        MethodData loaded = method("ncLoaded", fetch.getInvokes().stream().filter(m -> m.getClassName().equals(store.getName()) && params(m)));
        MethodData collector = dex.getMethodData(result.getProperty("chatCollect"));
        String flow = collector.getParamTypeNames().get(3);
        method("ncObserve", collector.getDeclaredClass().getMethods().stream().filter(m -> params(m, composer, flow)
            && m.getReturnTypeName().equals(obj) && m.getInvokes().contains(collector)));
        FieldData context = one("empty context", fields(collector).filter(f -> f.getTypeName().equals(f.getClassName())
            && implementing(f.getDeclaredClass(), collector.getParamTypeNames().get(2))));
        result.setProperty("ncContext", context.getClassName());
        result.setProperty("ncContextField", context.getName());
        result.setProperty("ncFlow", one("directory flow", model.getMethods().stream().filter(m -> !m.getName().equals("<init>"))
            .flatMap(Targets::fields).filter(f -> f.getClassName().equals(store.getName()) && f.getTypeName().equals(flow))).getName());
        String continuation = fetch.getParamTypeNames().get(1);
        method("ncRefresh", fetch.getInvokes().stream().filter(m -> params(m, store.getName(), continuation)));
        ClassData page = named(store.getName() + "$loadMoreConnections$2");
        method("ncNext", store.getMethods().stream().filter(m -> params(m, continuation)
            && m.getInvokes().stream().anyMatch(i -> i.getClassName().equals(page.getName()))));
        MethodData merge = one("page merge", page.getMethods().stream().filter(m -> m.getName().equals("invokeSuspend")));
        result.setProperty("ncFailure", one("coroutine failure", merge.getInvokes().stream()
            .filter(m -> params(m, obj) && m.getReturnTypeName().equals("void")).flatMap(Targets::fields)
            .filter(f -> f.getName().equals("exception") && f.getTypeName().equals("java.lang.Throwable"))).getClassName());
        // Load-more merges people first, then groups and the ordered list of ids.
        result.setProperty("ncPeople", fields(merge).filter(f -> f.getClassName().equals(loaded.getReturnTypeName())
            && f.getTypeName().equals("java.util.List")).findFirst().get().getName());
        result.setProperty("ncCursor", one("cursor", fields(merge).filter(f -> f.getClassName().equals(loaded.getReturnTypeName())
            && f.getTypeName().equals(text))).getName());
        ClassData repo = named(pairs + "PairsRepository");
        method("ncRepo", repo.getMethods().stream().filter(m -> params(m, session) && m.getReturnTypeName().equals(repo.getName())));
        MethodData lookup = method("ncDetail", find(MethodMatcher.create().usingStrings("ConnectionsInfoViewModel"))
            .flatMap(m -> m.getInvokes().stream()).filter(m -> m.getClassName().equals(repo.getName()) && params(m, text, continuation)));
        MethodData info = one("connection detail", lookup.getInvokes().stream().filter(m -> m.getName().equals("<init>")
            && m.getParamCount() == 3 && m.getParamTypeNames().subList(0, 2).equals(Arrays.asList(text, text))));
        List<FieldData> detail = fields(info).filter(f -> f.getTypeName().equals(text)).collect(Collectors.toList());
        result.setProperty("ncInfo", info.getClassName());
        result.setProperty("ncConnection", detail.get(0).getName());
        result.setProperty("ncSession", detail.get(1).getName());

        MethodData tile = one("network tile", named(pairs + "ConnectionsTabScreenKt").getMethods().stream()
            .filter(m -> params(m, composer, modifier, keys.getReturnTypeName(), action, "int", "int")));
        MethodData labels = one("panel labels", panel.getMethods().stream()
            .filter(m -> params(m, composer, modifier, text, "int", "int", "boolean"))
            .flatMap(m -> m.getInvokes().stream()).filter(m -> m.getName().equals("<init>") && params(m, text, "int"))
            .flatMap(m -> m.getDeclaredClass().getMethods().stream()).filter(m -> m.getName().equals("invoke")));
        MethodData more = one("show more", find(MethodMatcher.create().usingStrings("connections-collaborating:")));
        MethodData less = one("show less", find(MethodMatcher.create().paramTypes(composer, modifier, action, "int", "int", "int",
            "boolean", "boolean")).filter(m -> m.getDeclaredClass().getMethods().stream().anyMatch(i ->
                params(i, composer, modifier, text, "int", "int", "boolean", "boolean", "boolean"))));
        method("ncString", tile.getInvokes().stream().filter(m -> params(m, composer, "int") && m.getReturnTypeName().equals(text)));
        // Only the panel label lambda references the translated Network string.
        result.setProperty("ncStrings", Stream.of(screen, tile, labels, more, less)
            .flatMap(m -> m.getUsingNumbers().stream()).filter(n -> n.getBitWidth() == 32)
            .map(n -> n.intValue()).filter(i -> i >>> 24 == 0x7f)
            .distinct().map(String::valueOf).collect(Collectors.joining(",")));
    }

    // The constructor stores muse id, display name, agent name, chat session and connection id in that order.
    private static List<FieldData> connectionStrings(MethodData constructor) {
        List<FieldData> names = fields(constructor).filter(f -> f.getTypeName().equals("java.lang.String")).collect(Collectors.toList());
        if (names.size() != 5) throw new IllegalStateException("connection strings");
        return names;
    }

    private void peerImages() {
        String text = "java.lang.String";
        MethodData screen = one("history screen", find(MethodMatcher.create().usingStrings("pairs-history:", "pairs-history")));
        MethodData row = one("history row", screen.getDeclaredClass().getMethods().stream()
            .filter(m -> m.getParamCount() == 8 && m.getParamTypeNames().get(5).equals(FUNCTION)));
        result.setProperty("peerRow0", row.getDescriptor());
        List<MethodData> callers = row.getCallers().stream().distinct().collect(Collectors.toList());
        for (int i = 0; i < callers.size(); i++) result.setProperty("peerCaller" + i, callers.get(i).getDescriptor());
        MethodData connection = one("history connection", named(row.getParamTypeNames().get(3)).getMethods().stream()
            .filter(m -> m.getName().equals("<init>")));
        result.setProperty("peerChat", connectionStrings(connection).get(3).getName());
        MethodData message = method("peerMessage", named(row.getParamTypeNames().get(4)).getMethods().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 6));
        List<String> types = message.getParamTypeNames();
        if (!types.equals(Arrays.asList(text, "long", types.get(2), text, "long", "long"))) throw new IllegalStateException("history message");
        // The constructor stores its arguments in order.
        List<FieldData> stored = fields(message).filter(f -> types.contains(f.getTypeName())).collect(Collectors.toList());
        for (int i = 0; i < types.size(); i++) {
            if (stored.size() != types.size() || !stored.get(i).getTypeName().equals(types.get(i)))
                throw new IllegalStateException("history message fields");
            result.setProperty("peerField" + i, stored.get(i).getName());
        }
    }

    private static boolean implementing(ClassData type, String wanted) {
        return type.getInterfaces().stream().anyMatch(i -> i.getName().equals(wanted));
    }

    private void callButton() {
        MethodData provider = headerProvider("callButton", "hatch-voice-call-button");
        String function = "kotlin.jvm.functions.Function0";
        result.setProperty("callClick", one("call click", provider.getReturnType().getFields().stream()
            .filter(f -> f.getTypeName().equals(function))).getName());
        MethodData callback = one("call callback", provider.getInvokes().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamCount() == 7
                && m.getDeclaredClass().getInterfaces().stream().anyMatch(i -> i.getName().equals(function))));
        // The third capture holds the same voice state used by the provider.
        List<FieldData> captures = fields(callback).filter(f -> f.getTypeName().equals("java.lang.Object"))
            .collect(Collectors.toList());
        if (captures.size() != 6) throw new IllegalStateException("call captures");
        result.setProperty("callCallback", callback.getClassName());
        result.setProperty("callHolder", captures.get(2).getName());
        String holder = "com.facebook.aura.partners.voice.state.VoiceCallStateHolder";
        method("callBusy", named(holder).getMethods().stream().filter(m -> params(m)
            && m.getReturnTypeName().equals("boolean") && m.getCallers().stream().anyMatch(c -> c.getParamCount() == 3
                && c.getParamTypeNames().get(0).equals("android.content.Context")
                && enumHas(c.getReturnTypeName(), "BUSY") && enumHas(c.getReturnTypeName(), "MIC_PERMISSION_REQUIRED"))));
    }

    private void header(String key, String tag) {
        MethodData provider = headerProvider(key, tag);
        if (key.equals("gift")) return;
        one("plans variant", fields(provider).filter(f -> f.getClassName().equals(f.getTypeName()))
            .map(FieldData::getClassName).distinct().filter(type -> enumHas(type, "PLANS") && enumHas(type, "TOKENS_SHEET")));
        FieldData click = one("click", provider.getReturnType().getFields().stream()
            .filter(f -> f.getTypeName().equals("kotlin.jvm.functions.Function0")));
        result.setProperty("click", click.getName());
        String obj = "java.lang.Object";
        MethodData lambda = one("plans callback", provider.getInvokes().stream()
            .filter(m -> m.getName().equals("<init>") && params(m, obj, obj, obj, obj, "int")));
        // The second capture is the header variant.
        List<FieldData> captures = fields(lambda).filter(f -> f.getTypeName().equals(obj)).collect(Collectors.toList());
        if (captures.size() != 4) throw new IllegalStateException("plans captures");
        result.setProperty("callback", lambda.getClassName());
        result.setProperty("variant", captures.get(1).getName());
    }

    private boolean enumHas(String type, String value) {
        return named(type).getMethods().stream().anyMatch(m -> m.getName().equals("<clinit>")
            && m.getUsingStrings().contains(value));
    }

    private void usageCta() {
        method("usageCta", find(MethodMatcher.create().usingStrings("hatch-subscription-usage-cta"))
            .filter(m -> m.getParamCount() == 17 && enumHas(m.getParamTypeNames().get(1), "UPGRADE")));
    }

    private void statusLink() {
        MethodData owner = one(STATUS_LINK, find(MethodMatcher.create().usingStrings(STATUS_LINK))
            .filter(m -> m.getParamCount() == 9));
        String modifier = owner.getParamTypeNames().get(1);
        method("statusLink", owner.getInvokes().stream().filter(m -> params(m, modifier, "java.lang.String")
            && m.getReturnTypeName().equals(modifier)));
    }

    private void banner() {
        MethodData host = one("banner host", find(MethodMatcher.create().usingStrings("dismissed_"))
            .filter(m -> m.getParamCount() == 5));
        MethodData card = method("banner", host.getInvokes().stream().filter(m -> m.getClassName().equals(host.getClassName())
            && m.getParamCount() == 7 && m.getParamTypeNames().get(1).equals(host.getParamTypeNames().get(1))));
        FieldData type = one("banner type", named(card.getParamTypeNames().get(2)).getFields().stream()
            .filter(f -> !f.getTypeName().equals("java.lang.String") && enumHas(f.getTypeName(), "SUBSCRIPTIONS")));
        result.setProperty("bannerType", type.getName());
    }

    private void leaf(String key, String tag) {
        MethodData host = one(tag, find(MethodMatcher.create().usingStrings(tag))
            .filter(m -> m.getParamCount() == 5));
        method(key, host.getInvokes().stream()
            .filter(m -> m.getParamCount() == 6 && m.getParamTypeNames().get(1).equals(host.getParamTypeNames().get(1))));
    }

    private void graphics() {
        MethodData wrap = method("wrapper", find(MethodMatcher.create().name("<init>").paramTypes("android.graphics.RenderEffect")));
        String effect = wrap.getDeclaredClass().getSuperClass().getName();
        MethodData setter = method("effect", find(MethodMatcher.create().paramTypes(effect).returnType("void"))
            .filter(m -> Modifier.isAbstract(m.getModifiers()) && m.getDeclaredClass().getMethods().size() > 1));
        String scope = setter.getDeclaredClass().getDescriptor();
        method("graphicsLayer", find(MethodMatcher.create().paramTypes(null, FUNCTION))
            .filter(m -> m.getReturnTypeName().equals(m.getParamTypeNames().get(0))
                && m.getAnnotations().toString().contains(scope)));
    }

    private void rest() {
        result.setProperty("handoff", one("handoff", named(REST).getFields().stream()
            .filter(f -> Modifier.isStatic(f.getModifiers()) && f.getTypeName().equals("boolean"))).getName());
    }

    private void pill() {
        method("idle", lambda(3, "$isTakeoverAvatar", "$isHostVisible", "$this_Box"));
    }

    private void call() {
        MethodData media = method("media", find(MethodMatcher.create().paramCount(52, 255))
            .filter(m -> m.getParamTypeNames().get(47).equals("int")
                && m.getParamTypeNames().get(51).equals("long")));
        result.setProperty("mask", "47");
        result.setProperty("backdrop", "51");
        method("callLayer", media.getInvokes().stream().filter(m -> m.getClassName().equals(media.getClassName())
            && m.getParamCount() == 4 && m.getParamTypeNames().get(3).equals("long")
            && m.getInvokes().stream().anyMatch(i -> params(i, m.getReturnTypeName(), FUNCTION))
            && m.getParamTypeNames().get(0).equals(m.getReturnTypeName())));
    }

    private void avatar() {
        String shape = dex.getMethodData(result.getProperty("callLayer")).getParamTypeNames().get(1);
        MethodData avatar = method("avatar", dex.getMethodData(result.getProperty("idle")).getInvokes().stream()
            .filter(m -> m.getParamTypeNames().contains(shape) && m.getParamTypeNames().contains("boolean")));
        // The restart lambda captures the parameters in source order, which numbers the bits for defaults and changes.
        List<String> source = one("avatar restart", avatar.getInvokes().stream()
            .filter(m -> m.getName().equals("<init>") && m.getParamTypeNames().contains(shape))).getParamTypeNames();
        List<String> types = avatar.getParamTypeNames();
        int bit = source.indexOf(shape);
        if (!source.get(bit - 1).equals("boolean")) throw new IllegalStateException("avatar ring");
        result.setProperty("avatarShape", String.valueOf(types.indexOf(shape)));
        result.setProperty("avatarShapeBit", String.valueOf(bit));
        result.setProperty("avatarRing", String.valueOf(types.indexOf("boolean") + Collections.frequency(source.subList(0, bit - 1), "boolean")));
        result.setProperty("avatarRingBit", String.valueOf(bit - 1));
        result.setProperty("avatarChanged", String.valueOf(types.indexOf("int")));
        result.setProperty("avatarDefaults", String.valueOf(types.lastIndexOf("int")));
        String rounded = one("rounded shape", find(MethodMatcher.create().name("toString").usingStrings("RoundedCornerShape(topStart = "))).getClassName();
        method("percentShape", find(MethodMatcher.create().paramTypes("int").returnType(rounded)));
    }

    private void widgetCorner() {
        String radius = one("corner radius", find(MethodMatcher.create().name("toString").usingStrings("CornerRadiusModifier(radius="))).getClassName();
        method("widgetCorner", dex.getMethodData(result.getProperty("row")).getInvokes().stream()
            .filter(m -> m.getParamCount() == 2 && m.getParamTypeNames().get(1).equals("float")
                && m.getInvokes().stream().anyMatch(i -> i.getClassName().equals(radius))));
    }

    private void takeover() {
        if (!result.containsKey("idle")) return;
        MethodData pill = dex.getMethodData(result.getProperty("idle"));
        for (String name : new String[]{"$takeover", "$isTakeoverAvatar", "$isHostVisible"})
            one(name, pill.getDeclaredClass().getFields().stream().filter(f -> f.getName().equals(name)));
        FieldData visible = one("media visibility", fields(pill).filter(f -> f.getTypeName().equals(STATE)
            && !f.getClassName().equals(pill.getClassName())));
        FieldData state = one("takeover state", fields(pill).filter(f -> f.getTypeName().equals(visible.getClassName())));
        result.setProperty("takeover", state.getClassName());
        result.setProperty("state", state.getName());
        result.setProperty("stateClass", visible.getClassName());
        result.setProperty("visible", visible.getName());
        ClassData box = one("box", pill.getDeclaredClass().getFields().stream()
            .filter(f -> f.getName().equals("$this_Box"))).getType();
        String modifier = one("modifier", box.getMethods().stream()
            .filter(m -> m.getParamCount() == 1 && m.getReturnTypeName().equals(m.getParamTypeNames().get(0)))).getReturnTypeName();
        // Alpha compares with 1f before allocating the layer. Rotation compares with zero.
        method("alpha", find(MethodMatcher.create().paramTypes(modifier, "float").returnType(modifier))
            .filter(m -> !Modifier.isAbstract(m.getModifiers()) && m.getOpNames().get(0).equals("const/high16") && m.getInvokes().stream()
                .anyMatch(i -> i.getName().equals("<init>") && i.getParamCount() == 11)));
    }
}
