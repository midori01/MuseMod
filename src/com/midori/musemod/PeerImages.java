package com.midori.musemod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// The other Muse names its images by file name only. Muse then looks in the user's own workspace, but received files are
// stored with the conversation.
final class PeerImages {
    private static final Pattern IMAGE = Pattern.compile("(!\\[[^\\]\\n]*\\]\\()([^()/:<>?#\\s]+\\.\\w+\\))");

    static void install() {
        Hooks.install("peer_images", "peerImages", () -> {
            Hooks.require("peerImages");
            Method row = Hooks.method("peerRow0");
            Constructor<?> message = Hooks.constructor("peerMessage");
            Class<?> type = message.getDeclaringClass();
            Field chat = Hooks.findField(row.getParameterTypes()[3], Hooks.targets.getProperty("peerChat"));
            Field[] fields = new Field[6];
            for (int i = 0; i < fields.length; i++) fields[i] = Hooks.findField(type, Hooks.targets.getProperty("peerField" + i));
            // Muse compares messages by identity, so each one keeps its copy.
            Map<Object, Object> copies = Collections.synchronizedMap(new WeakHashMap<>());
            Hooks.deoptimize("peerImages", "peerCaller");
            Hooks.hook(row, new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    Object original = param.args[4], session = chat.get(param.args[3]);
                    if (session == null || !"PEER_AGENT".equals(String.valueOf(fields[2].get(original)))) return;
                    Object copy = copies.get(original);
                    if (copy == null) {
                        Matcher image = IMAGE.matcher((String) fields[3].get(original));
                        if (!image.find()) return;
                        Object[] args = new Object[fields.length];
                        for (int i = 0; i < args.length; i++) args[i] = fields[i].get(original);
                        args[3] = image.replaceAll("$1sandbox://workspace/side-chats/" + Matcher.quoteReplacement((String) session) + "/shared/$2");
                        copies.put(original, copy = message.newInstance(args));
                    }
                    param.args[4] = copy;
                }
            });
        });
    }
}
