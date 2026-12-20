package ma.glsid.business;

import java.math.BigDecimal;
import java.util.*;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class Api {
    private final CommandGateway commands;
    private final Views views;
    private final References references;
    private final String role;
    public Api(CommandGateway commands, Views views, References references, @Value("${service.role:customer}") String role) {
        this.commands=commands; this.views=views; this.references=references; this.role=role;
    }
    private void check(String kind) {
        if (!(role.equals(kind) || role.equals("inventory") && kind.equals("category"))
                || role.equals("analytics")) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    @GetMapping("/{kind}")
    public List<Map<String,Object>> list(@PathVariable String kind) { check(kind); return views.list(kind); }
    @GetMapping("/{kind}/{id}")
    public Map<String,Object> get(@PathVariable String kind,@PathVariable String id) {
        check(kind);
        return views.find(id,kind).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @PostMapping("/{kind}")
    public Map<String,Object> create(@PathVariable String kind,@RequestBody Map<String,Object> body) {
        check(kind);
        Map<String,Object> data=new LinkedHashMap<>(body);
        switch(kind) {
            case "customer" -> {
                required(data,"nom","adresse","email","telephone");
                if (!data.get("email").toString().contains("@")) bad("Adresse mail invalide");
            }
            case "category" -> required(data,"nom","description");
            case "inventory" -> {
                required(data,"nom","categoryId","etat");
                number(data,"prix",false); number(data,"quantite",true);
                if (!Set.of("DISPONIBLE","RUPTURE","PRODUCTION","ABANDON").contains(data.get("etat"))) bad("État invalide");
                if (views.find(data.get("categoryId").toString(),"category").isEmpty()) bad("Catégorie inconnue");
            }
            case "order" -> {
                required(data,"customerId","dateLivraison","adresseLivraison","lignes");
                references.get("customer",data.get("customerId").toString());
                if (!(data.get("lignes") instanceof List<?> lines) || lines.isEmpty()) bad("Lignes requises");
                BigDecimal total=BigDecimal.ZERO;
                List<Map<String,Object>> normalized=new ArrayList<>();
                for (Object raw : (List<?>)data.get("lignes")) {
                    if (!(raw instanceof Map<?,?>)) bad("Ligne invalide");
                    Map<String,Object> line=new LinkedHashMap<>((Map<String,Object>)raw);
                    required(line,"productId");
                    Map<String,Object> product=references.get("inventory",line.get("productId").toString());
                    if (!"DISPONIBLE".equals(product.get("etat"))) bad("Produit indisponible");
                    line.put("prixUnitaire",product.get("prix"));
                    BigDecimal qty=number(line,"quantite",true), price=number(line,"prixUnitaire",false);
                    if (qty.compareTo(number(product,"quantite",true))>0) bad("Stock insuffisant");
                    if (qty.signum() <= 0) bad("Quantité positive requise");
                    BigDecimal discount=number(line,"remise",false);
                    if (discount.compareTo(BigDecimal.valueOf(100))>0) bad("Remise supérieure à 100");
                    line.put("id",UUID.randomUUID().toString());
                    normalized.add(line);
                    total=total.add(price.multiply(qty).multiply(BigDecimal.ONE.subtract(discount.movePointLeft(2))));
                }
                data.put("lignes",normalized); data.put("total",total);
                data.put("dateCommande",java.time.LocalDate.now().toString()); data.put("status","CREE");
            }
            default -> bad("Type inconnu");
        }
        String id=kind+"-"+UUID.randomUUID();
        commands.sendAndWait(new Domain.Create(id,kind,data));
        return Map.of("id",id);
    }
    @PatchMapping("/order/{id}")
    public Map<String,Object> status(@PathVariable String id,@RequestBody Map<String,Object> body) {
        check("order"); required(body,"status");
        if (views.find(id,"order").isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try { commands.sendAndWait(new Domain.Change(id,Map.of("status",body.get("status")))); }
        catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Transition impossible",e); }
        return Map.of("id",id);
    }
    @PatchMapping("/{kind}/{id}")
    public Map<String,Object> update(@PathVariable String kind,@PathVariable String id,@RequestBody Map<String,Object> body) {
        check(kind);
        if (kind.equals("order")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (views.find(id,kind).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Set<String> allowed=switch(kind) {
            case "customer" -> Set.of("nom","adresse","email","telephone");
            case "category" -> Set.of("nom","description");
            case "inventory" -> Set.of("nom","categoryId","prix","quantite","etat");
            default -> Set.of();
        };
        if (body.isEmpty() || !allowed.containsAll(body.keySet())) bad("Champs invalides");
        body.forEach((key,value)-> { if (value==null || value.toString().isBlank()) bad("Valeur vide"); });
        if (body.containsKey("prix")) number(body,"prix",false);
        if (body.containsKey("quantite")) number(body,"quantite",true);
        if (body.containsKey("etat") && !Set.of("DISPONIBLE","RUPTURE","PRODUCTION","ABANDON").contains(body.get("etat"))) bad("État invalide");
        if (body.containsKey("categoryId") && views.find(body.get("categoryId").toString(),"category").isEmpty()) bad("Catégorie inconnue");
        commands.sendAndWait(new Domain.Change(id,body));
        return Map.of("id",id);
    }
    private static void required(Map<String,Object> data,String... names) {
        for (String n:names) if (data.get(n)==null || data.get(n).toString().isBlank()) bad("Champ requis : "+n);
    }
    private static BigDecimal number(Map<String,Object> data,String name,boolean integer) {
        try {
            BigDecimal v=new BigDecimal(data.get(name).toString());
            if (v.signum()<0 || integer && v.stripTrailingZeros().scale()>0) throw new IllegalArgumentException();
            return v;
        } catch (RuntimeException e) { bad("Valeur invalide : "+name); return null; }
    }
    private static void bad(String message) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
}
