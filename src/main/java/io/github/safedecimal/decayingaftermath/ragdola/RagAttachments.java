package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.ModelRig;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Identifies which hitboxes share a physical body without changing the published rig. */
final class RagAttachments {
    private static final Set<String> FACE = Set.of("snout", "muzzle", "nose", "mouth", "jaw", "mandible",
            "beak", "bill", "tongue", "lip", "lips", "teeth", "tooth", "tusk", "tusks",
            "ear", "ears", "horn", "horns", "antler", "antlers", "whisker", "whiskers", "comb", "wattle");

    private RagAttachments() {}

    static int[] owners(List<Segment> parts) {
        Map<String, Integer> byPath = new HashMap<>();
        int[] primary = new int[parts.size()], owners = new int[parts.size()];
        String[] names = new String[parts.size()];
        boolean[] heads = new boolean[parts.size()];
        int headCount = 0, soleHead = -1;
        for (int i = 0; i < parts.size(); i++) {
            Segment part = parts.get(i);
            String path = nodePath(part.name());
            primary[i] = owners[i] = i;
            if (path.startsWith("/")) {
                // ModelRig emits the primary solid first. Remaining cubes share its pivot.
                Integer first = byPath.putIfAbsent(path, i);
                if (first != null) primary[i] = first;
            }
            names[i] = ModelRig.leaf(path);
            if (primary[i] == i && part.part() == BodyPart.HEAD && isHead(names[i])) {
                heads[i] = true;
                soleHead = i;
                headCount++;
            }
        }
        for (int i = 1; i < parts.size(); i++) {
            if (primary[i] != i) continue;
            // A coat encloses the torso and a hat encloses the skull. Independent
            // joints on these nested boxes can brace the body or fight the neck.
            String path = nodePath(parts.get(i).name());
            // The folded sleeves are one continuous model across the chest.
            // A separate joint for either side can twist the other into the
            // face on contact, especially on the baby's nested arm nodes.
            // Keep each original collider and transmit its impulse to the chest.
            if ((path.equals("/arms") || path.startsWith("/arms/"))
                    && names[0].equals("body")) {
                owners[i] = 0;
                continue;
            }
            if (names[i].equals("jacket") && parts.get(i).parent() >= 0
                    && names[parts.get(i).parent()].equals("body")) {
                owners[i] = primary[parts.get(i).parent()];
                continue;
            }
            if (!isFace(names[i]) && !path.contains("/head/hat")) continue;
            int parent = parts.get(i).parent();
            while (parent >= 0 && !heads[primary[parent]]) parent = parts.get(parent).parent();
            if (parent >= 0) owners[i] = primary[parent];
            // Some models put the beak or muzzle alongside the head at the root.
            else if (headCount == 1 && !isAncestor(parts, primary, i, soleHead)) owners[i] = soleHead;
        }
        for (int i = 1; i < parts.size(); i++) owners[i] = owners[primary[i]];
        return owners;
    }

    static String partName(Segment part) {
        return ModelRig.leaf(nodePath(part.name()));
    }

    private static String nodePath(String name) {
        int suffix = name.lastIndexOf('#');
        return name.startsWith("/") && suffix >= 0 ? name.substring(0, suffix) : name;
    }

    private static boolean isAncestor(List<Segment> parts, int[] primary, int ancestor, int child) {
        for (int parent = parts.get(child).parent(); parent >= 0; parent = parts.get(parent).parent()) {
            if (primary[parent] == ancestor) return true;
        }
        return false;
    }

    static boolean isHead(String name) {
        return switch (name) {
            case "head", "skull", "real_head", "center_head", "left_head", "right_head",
                    "head_center", "head_left", "head_right", "segment0" -> true;
            default -> false;
        };
    }

    private static boolean isFace(String name) {
        if (name.equals("red_thing")) return true;
        for (String word : name.split("[_-]")) if (FACE.contains(word)) return true;
        return false;
    }
}
