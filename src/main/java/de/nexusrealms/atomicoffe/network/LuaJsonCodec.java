package de.nexusrealms.atomicoffe.network;

import com.google.gson.*;
import org.luaj.vm2.*;

/**
 * Converts between {@link LuaTable} instances and JSON strings using Gson.
 *
 * <p>Handles primitives (string, number, boolean) and nested tables.
 * Array-like tables (integer keys 1..n) become JSON arrays.
 * Mixed/hash tables become JSON objects.
 */
public class LuaJsonCodec {

    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private LuaJsonCodec() {}

    /** Convert a {@link LuaTable} to a compact JSON string. */
    public static String encode(LuaTable table) {
        return GSON.toJson(tableToElement(table));
    }

    /** Convert a JSON string back to a fresh {@link LuaTable}. */
    public static LuaTable decode(String json) {
        try {
            JsonElement el = JsonParser.parseString(json);
            LuaValue value = elementToLua(el);
            if (value instanceof LuaTable t) return t;
        } catch (Exception ignored) {}
        return new LuaTable();
    }

    // -----------------------------------------------------------------------
    // LuaTable → JsonElement
    // -----------------------------------------------------------------------

    private static JsonElement tableToElement(LuaTable t) {
        // Detect array-like table: keys are consecutive integers from 1
        int length = t.length();
        if (length > 0) {
            boolean array = true;
            for (int i = 1; i <= length; i++) {
                if (t.rawget(i).isnil()) { array = false; break; }
            }
            if (array) {
                JsonArray arr = new JsonArray();
                for (int i = 1; i <= length; i++) arr.add(luaToElement(t.rawget(i)));
                return arr;
            }
        }
        // Otherwise treat as an object
        JsonObject obj = new JsonObject();
        LuaValue key = LuaValue.NIL;
        while (true) {
            org.luaj.vm2.Varargs n = t.next(key);
            if (n.arg1().isnil()) break;
            key = n.arg1();
            obj.add(key.tojstring(), luaToElement(n.arg(2)));
        }
        return obj;
    }

    private static JsonElement luaToElement(LuaValue v) {
        if (v.isnil())     return JsonNull.INSTANCE;
        if (v.isboolean()) return new JsonPrimitive(v.toboolean());
        if (v.isint())     return new JsonPrimitive(v.toint());
        if (v.isnumber())  return new JsonPrimitive(v.todouble());
        if (v.isstring())  return new JsonPrimitive(v.tojstring());
        if (v instanceof LuaTable lt) return tableToElement(lt);
        return new JsonPrimitive(v.tojstring());
    }

    // -----------------------------------------------------------------------
    // JsonElement → LuaValue
    // -----------------------------------------------------------------------

    private static LuaValue elementToLua(JsonElement el) {
        if (el == null || el.isJsonNull()) return LuaValue.NIL;
        if (el.isJsonPrimitive()) {
            JsonPrimitive p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return LuaValue.valueOf(p.getAsBoolean());
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d == Math.floor(d) && !Double.isInfinite(d)) return LuaValue.valueOf((int) d);
                return LuaValue.valueOf(d);
            }
            return LuaValue.valueOf(p.getAsString());
        }
        if (el.isJsonArray()) {
            LuaTable arr = new LuaTable();
            int i = 1;
            for (JsonElement item : el.getAsJsonArray()) arr.set(i++, elementToLua(item));
            return arr;
        }
        if (el.isJsonObject()) {
            LuaTable obj = new LuaTable();
            for (var entry : el.getAsJsonObject().entrySet()) {
                obj.set(entry.getKey(), elementToLua(entry.getValue()));
            }
            return obj;
        }
        return LuaValue.NIL;
    }
}
