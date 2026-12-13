package app.nestkeep.inventory;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class InventoryStore {
    public static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final Object LOCK = new Object();
    private final AtomicFile file;
    public InventoryStore(Context context) { file = new AtomicFile(new File(context.getFilesDir(), "inventory-v2.json")); }
    public String load() {
        synchronized (LOCK) {
            if (!file.getBaseFile().exists() && !new File(file.getBaseFile()+".bak").exists()) return initial();
            try { String json = new String(file.readFully(), StandardCharsets.UTF_8); validate(json); return json; }
            catch (Exception error) { throw new IllegalStateException("Saved inventory could not be read. Your file has been preserved.", error); }
        }
    }
    public void save(String json) {
        synchronized (LOCK) {
            try {
                validate(json); FileOutputStream output = null;
                try { output = file.startWrite(); output.write(json.getBytes(StandardCharsets.UTF_8)); file.finishWrite(output); }
                catch (Exception error) { if (output != null) file.failWrite(output); throw error; }
            } catch (Exception error) { throw new IllegalStateException("Inventory could not be saved. Existing data is preserved.", error); }
        }
    }
    public static void validate(String json) throws Exception {
        if (json == null || json.length() > MAX_BYTES) throw new IllegalArgumentException("Inventory is too large.");
        JSONObject root = new JSONObject(json);
        JSONArray locations = root.getJSONArray("locations"), items = root.getJSONArray("items");
        if (locations.length() > 500 || items.length() > 2000) throw new IllegalArgumentException("Too many records.");
        Map<String,String> parents = new HashMap<>();
        for (int index=0;index<locations.length();index++) {
            JSONObject entry = locations.getJSONObject(index); String id = entry.getString("id");
            if (!id.matches("[a-zA-Z0-9_-]+") || parents.containsKey(id) || entry.getString("name").trim().isEmpty()) throw new IllegalArgumentException("Invalid location.");
            parents.put(id, entry.isNull("parent") ? null : entry.getString("parent"));
        }
        Rules.validateParents(parents); Set<String> ids = new HashSet<>();
        for (int index=0;index<items.length();index++) {
            JSONObject item = items.getJSONObject(index); String id = item.get("id").toString();
            double quantity = item.getDouble("qty"); String expiry = item.optString("expiry"); String purchase = item.optString("purchaseDate");
            if (!ids.add(id) || item.getString("name").trim().isEmpty() || !parents.containsKey(item.getString("loc")) || quantity<0 || quantity>999999 || quantity!=Math.floor(quantity)) throw new IllegalArgumentException("Invalid item.");
            if (!expiry.isEmpty() && !Rules.validDate(expiry) || !purchase.isEmpty() && !Rules.validDate(purchase)) throw new IllegalArgumentException("Invalid date.");
        }
        JSONArray shopping=root.optJSONArray("shoppingItems");
        if (shopping!=null) { if(shopping.length()>2000) throw new IllegalArgumentException("Shopping list is too large."); Set<String> shopIds=new HashSet<>();
            for(int index=0;index<shopping.length();index++){JSONObject item=shopping.getJSONObject(index);double quantity=item.getDouble("qty");if(!shopIds.add(item.getString("id"))||item.getString("name").trim().isEmpty()||quantity<1||quantity>999999||quantity!=Math.floor(quantity))throw new IllegalArgumentException("Invalid shopping item.");}
        }
    }
    private static String initial() {
        return """
        {"items":[],"locations":[
        {"id":"home","name":"Home","parent":null,"icon":"home"},
        {"id":"study","name":"Study","parent":"home","icon":"book","color":"blue"},
        {"id":"kitchen","name":"Kitchen","parent":"home","icon":"kitchen","color":"green"},
        {"id":"hall","name":"Living room","parent":"home","icon":"sofa","color":"pink"},
        {"id":"storage","name":"Storage","parent":"home","icon":"archive"},
        {"id":"cupboard","name":"Cupboard","parent":"study","icon":"archive","color":"blue"},
        {"id":"docs","name":"Documents","parent":"cupboard","icon":"folder"},
        {"id":"warranty","name":"Warranties","parent":"cupboard","icon":"folder"},
        {"id":"box","name":"Electronics box","parent":"storage","icon":"box","color":"blue"},
        {"id":"firstaid","name":"First-aid box","parent":"storage","icon":"medical","color":"pink"}],
        "shoppingItems":[],"notes":[],"theme":"system","categoryNames":["Food","Household","Personal care","Electronics","Other"],"recentStoreNames":[],"appearance":{"amoled":false,"glass":true}}
        """;
    }
}
