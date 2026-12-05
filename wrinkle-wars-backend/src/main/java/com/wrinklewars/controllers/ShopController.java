package com.wrinklewars.controllers;
import com.wrinklewars.security.*;
import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.services.*;
import com.wrinklewars.repositories.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

/**
 * Exposes pack purchase, pack inventory, opening and card collection operations.
 */
@RestController
@RequestMapping("/api")
public class ShopController {
    private final ShopService shopService;
    private final SessionIdentityService sessionIdentity;
    private final CardInstanceRepository instances;
    public ShopController(ShopService shopService,SessionIdentityService sessionIdentity,CardInstanceRepository instances) {
        this.shopService=shopService;this.sessionIdentity=sessionIdentity;this.instances=instances;
    }
    @GetMapping("/packs") public List<PackData> packs() {return shopService.packs();}
    @PostMapping("/packs/{id}/buy") public PurchaseResult buy(@PathVariable Integer id,HttpServletRequest request) {
        String code=shopService.packs().stream().filter(p -> id.equals(p.id())).findFirst().orElseThrow(()->new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,"Pacchetto non trovato")).code();
        return shopService.purchase(sessionIdentity.require(request).getId(),code);
    }
    @PostMapping("/shop/purchase") public PurchaseResult buyLegacy(@RequestBody Map<String,String> request,HttpServletRequest http) {
        return shopService.purchase(sessionIdentity.require(http).getId(),request.get("pack"));
    }
    @GetMapping("/shop/packs") public List<PackData> packsLegacy() {return packs();}
    @GetMapping("/inventory/packs") public List<PurchaseResult> inventory(HttpServletRequest request) {
        return shopService.inventory(sessionIdentity.require(request).getId());
    }
    @PostMapping("/inventory/packs/{id}/open") public List<CardData> open(@PathVariable Long id,HttpServletRequest request) {
        return shopService.open(sessionIdentity.require(request).getId(),id);
    }
    @GetMapping({"/collection","/shop/collection"}) public List<CollectionCardData> collection(HttpServletRequest request) {
        Integer userId=sessionIdentity.require(request).getId();
        return instances.findByUserId(userId).stream().collect(
            java.util.stream.Collectors.groupingBy(CardInstance::getCardId,java.util.stream.Collectors.counting()))
            .entrySet().stream().map(x -> new CollectionCardData(x.getKey(),x.getValue())).toList();
    }
    private Integer safeId(String code) {return switch(code) {case "MEMORIES"->1;case "MEDALS"->2;case "RELICS"->3;default->-1;};}
}
