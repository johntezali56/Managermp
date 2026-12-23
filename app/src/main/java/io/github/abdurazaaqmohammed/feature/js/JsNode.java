package io.github.abdurazaaqmohammed.feature.js;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** One node of a parsed JavaScript file. The meaning of value, flags and children depends on type. */
final class JsNode {
    String type;
    String value;
    /** computed member, prefix update, async function, computed key. */
    boolean flag;
    /** optional chaining, generator function, delegating yield. */
    boolean flag2;
    final List<JsNode> kids = new ArrayList<>();

    JsNode(String type) {
        this.type = type;
    }

    JsNode(String type, String value, JsNode... children) {
        this.type = type;
        this.value = value;
        kids.addAll(Arrays.asList(children));
    }

    boolean is(String t) {
        return type.equals(t);
    }

    JsNode kid(int i) {
        return kids.get(i);
    }

    JsNode add(JsNode child) {
        kids.add(child);
        return this;
    }

    /** Turns this node into a copy of other, so every parent sees the replacement. */
    void become(JsNode other) {
        type = other.type;
        value = other.value;
        flag = other.flag;
        flag2 = other.flag2;
        List<JsNode> copy = new ArrayList<>(other.kids);
        kids.clear();
        kids.addAll(copy);
    }

    JsNode copy() {
        JsNode n = new JsNode(type);
        n.value = value;
        n.flag = flag;
        n.flag2 = flag2;
        for (JsNode k : kids) n.kids.add(k.copy());
        return n;
    }

    static JsNode str(String s) {
        return new JsNode("Str", s);
    }

    static JsNode num(double d) {
        if (d < 0 || (d == 0 && 1 / d < 0)) return new JsNode("Unary", "-", num(-d));
        String text = d == Math.rint(d) && d < 1e15 ? Long.toString((long) d) : Double.toString(d);
        return new JsNode("Num", text);
    }

    static JsNode id(String name) {
        return new JsNode("Id", name);
    }
}
