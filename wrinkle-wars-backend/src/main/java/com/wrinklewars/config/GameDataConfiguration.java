package com.wrinklewars.config;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** Idempotently initialize lookup rows and the 80 original card records. */
@Configuration
public class GameDataConfiguration {
    /** Idempotent targeted upgrade of the streak record, after Hibernate adds the column. */
    @Bean @org.springframework.core.annotation.Order(14)
    CommandLineRunner initializeBestStreak(UserAccountRepository users) {
        return args -> users.initializeBestStreak();
    }
    /**
     * Seeds missing roles, catalog lookups and pack definitions before later startup runners.
     * Imports the original card CSV only when the card catalog is empty.
     */
    @Bean
    @org.springframework.core.annotation.Order(10)
    CommandLineRunner initialize(RoleRepository roles, CardTypeRepository cardTypes,
        GameModeConfigurationRepository gameModes, FactionCatalogRepository factions,
        RarityCatalogRepository rarity, NoteTypeRepository noteTypes,
        ConsumableCategoryRepository categories, CardCatalogRepository cards,
        ElderCardRepository elders, ConsumableCardRepository consumables,
        CardPackRepository packs, ElderPackContentsRepository elderContents,
        ConsumablePackContentsRepository consumableContents,
        FactionAdvantageRepository advantages, TransactionTypeRepository transactionTypes) {
        return args -> {
            if (roles.findByNameIgnoreCase("USER").isEmpty()) roles.save(new Role("USER", "Direttore"));
            if (roles.findByNameIgnoreCase("ADMIN").isEmpty()) roles.save(new Role("ADMIN", "Amministratore"));
            if (roles.findByNameIgnoreCase("OWNER").isEmpty()) roles.save(new Role("OWNER", "Proprietario"));
            if (roles.findByNameIgnoreCase("DEVELOPER").isEmpty()) roles.save(new Role("DEVELOPER", "Sviluppatore"));
            CardType elderCard = cardTypes.findByNameIgnoreCase("ELDER").orElseGet(() -> cardTypes.save(new CardType("ELDER", "Anziano combattente")));
            CardType consumableCard = cardTypes.findByNameIgnoreCase("CONSUMABLE").orElseGet(() -> cardTypes.save(new CardType("CONSUMABLE", "Oggetto")));
            GameModeConfiguration base = gameModes.findByNameIgnoreCase("BASE")
                .orElseGet(() -> gameModes.save(new GameModeConfiguration("BASE", "Rissa / Base")));
            GameModeConfiguration ailments = gameModes.findByNameIgnoreCase("AILMENTS")
                .orElseGet(() -> gameModes.save(new GameModeConfiguration("AILMENTS", "In arrivo")));
            for (String name : List.of("WISE", "GRUMBLERS", "NOSTALGIC", "FORGETFUL")) {
                if (factions.findByNameIgnoreCase(name).isEmpty()) factions.save(new FactionCatalog(name));
            }
            String[] cycle = {"WISE", "GRUMBLERS", "NOSTALGIC", "FORGETFUL"};
            if (advantages.count() == 0) for (int n=0;n<cycle.length;n++) {
                FactionAdvantage v = new FactionAdvantage();
                v.setStrongFactionId(factions.findByNameIgnoreCase(cycle[n]).orElseThrow().getId());
                v.setWeakFactionId(factions.findByNameIgnoreCase(cycle[(n+1)%4]).orElseThrow().getId());
                v.setAttackBonus((short) 1);
                advantages.save(v);
            }
            addRarity(rarity,"PORCELAIN",4,null,2,4,4,7);
            addRarity(rarity,"SILVER",3,8,3,5,5,8);
            addRarity(rarity,"GOLD",2,4,4,6,6,9);
            addRarity(rarity,"DIAMOND",1,2,5,7,8,11);
            for (String name : List.of("Curiosità", "Pettegolezzo")) if (noteTypes.findAll().stream().noneMatch(t -> t.getName().equalsIgnoreCase(name))) {
                NoteType t = new NoteType(); t.setName(name); noteTypes.save(t);
            }
            for (String name : List.of("Rimedi della nonna", "Imprevisti", "Cimeli di famiglia")) if (categories.findAll().stream().noneMatch(v -> v.getName().equalsIgnoreCase(name))) {
                ConsumableCategory ca = new ConsumableCategory(); ca.setName(name); categories.save(ca);
            }
            for (String name: List.of("DAILY_LOGIN", "CHALLENGE_REWARD", "PACK_PURCHASE", "STAFF_ADJUSTMENT"))
                if (transactionTypes.findAll().stream().noneMatch(t -> t.getName().equals(name))) {
                    TransactionType t = new TransactionType(); t.setName(name); transactionTypes.save(t);
                }
            // All 80 CSV entries, including the 15 consumables and their original notes.
            if (cards.count() == 0) {
                try (BufferedReader input = new BufferedReader(new InputStreamReader(
                    new ClassPathResource("cards.csv").getInputStream(),StandardCharsets.UTF_8))) {
                    input.readLine(); String line;
                    while ((line = input.readLine()) != null) {
                        List<String> f = csv(line);
                        if (f.size() < 13) throw new IllegalStateException("CSV carte incompleto: " + line);
                        boolean elder = "Anziano".equalsIgnoreCase(f.get(3));
                        String note = f.get(12).isBlank() ? null : f.get(12);
                        Integer noteTypeId = note == null ? null : noteTypes.findAll().stream()
                            .filter(t -> t.getName().equalsIgnoreCase(f.get(11))).findFirst().orElseThrow().getId();
                        CardCatalog card = cards.save(new CardCatalog(f.get(1),empty(f.get(2)),null,null,
                            elder ? elderCard.getId():consumableCard.getId(),noteTypeId,note));
                        if (elder) {
                            int factionId = factions.findByNameIgnoreCase(mapFaction(f.get(4))).orElseThrow().getId();
                            int rarityId = rarity.findByNameIgnoreCase(mapRarity(f.get(5))).orElseThrow().getId();
                            elders.save(new ElderCard(card.getId(),factionId,rarityId,
                                Short.parseShort(f.get(6)),Short.parseShort(f.get(7))));
                        } else {
                            ConsumableCard subject = new ConsumableCard();
                            subject.setCardId(card.getId());
                            subject.setConsumableCategoryId(categories.findAll().stream()
                                .filter(t -> t.getName().equalsIgnoreCase(f.get(9))).findFirst().orElseThrow().getId());
                            subject.setEffectCode(canonical(f.get(1)));
                            subject.setEffectText(f.get(10));
                            consumables.save(subject);
                        }
                    }
                }
            }
            createPack(packs,elderContents,rarity,base,"MEMORIES",100,new String[]{"PORCELAIN:4","SILVER:1"});
            createPack(packs,elderContents,rarity,base,"MEDALS",400,new String[]{"PORCELAIN:2","SILVER:2","GOLD:1"});
            createPack(packs,elderContents,rarity,base,"RELICS",1000,new String[]{"SILVER:2","GOLD:2","DIAMOND:1"});
            if (packs.findByName("DRAWER").isEmpty()) {
                CardPack pack = packs.save(new CardPack("DRAWER","In arrivo: consumabili",100,ailments.getId()));
                for (ConsumableCategory cat: categories.findAll()) {
                    ConsumablePackContents quota = new ConsumablePackContents();
                    quota.setPackId(pack.getId()); quota.setConsumableCategoryId(cat.getId()); quota.setQuantity((short)1);
                    consumableContents.save(quota);
                }
            }
        };
    }
    private static void addRarity(RarityCatalogRepository repo,String n,int copies,Integer max,int aMin,int aMax,int hMin,int hMax) {
        repo.findByNameIgnoreCase(n).orElseGet(() -> repo.save(new RarityCatalog(n,(short)copies,
            max == null ? null : max.shortValue(),(short)aMin,(short)aMax,(short)hMin,(short)hMax)));
    }
    private static void createPack(CardPackRepository repo, ElderPackContentsRepository content,
        RarityCatalogRepository rarity, GameModeConfiguration base, String name,int price,String[] entries) {
        if (repo.findByName(name).isPresent()) return;
        CardPack pack = repo.save(new CardPack(name,"Pacchetto " + name,price,base.getId()));
        for (String item: entries) {
            String[] parts = item.split(":");
            content.save(new ElderPackContents(pack.getId(),
                rarity.findByNameIgnoreCase(parts[0]).orElseThrow().getId(),Short.parseShort(parts[1])));
        }
    }
    /** Original CSV content is Italian; only database lookup codes are English. */
    private static String mapFaction(String italian) {
        return switch (italian.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "SAGGI" -> "WISE";
            case "BRONTOLONI" -> "GRUMBLERS";
            case "NOSTALGICI" -> "NOSTALGIC";
            case "SMEMORATI" -> "FORGETFUL";
            default -> throw new IllegalArgumentException("Unknown card faction: " + italian);
        };
    }
    private static String mapRarity(String italian) {
        return switch (italian.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "PORCELLANA" -> "PORCELAIN";
            case "ARGENTO" -> "SILVER";
            case "ORO" -> "GOLD";
            case "DIAMANTE" -> "DIAMOND";
            default -> throw new IllegalArgumentException("Unknown card rarity: " + italian);
        };
    }
    private static String canonical(String name) {
        return Normalizer.normalize(name,Normalizer.Form.NFD).replaceAll("\\p{M}","")
            .toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+","_").replaceAll("^_|_$","");
    }
    private static String empty(String s) { return s == null || s.isBlank() ? null : s; }
    private static List<String> csv(String line) {
        List<String> cols=new ArrayList<>(); StringBuilder value=new StringBuilder(); boolean quotes=false;
        for(int i=0;i<line.length();i++) {
            char ch=line.charAt(i);
            if(ch=='"') { if(quotes && i+1<line.length() && line.charAt(i+1)=='"') { value.append('"');i++; }
                else quotes=!quotes; }
            else if(ch==','&&!quotes) {cols.add(value.toString());value.setLength(0);}
            else value.append(ch);
        }
        cols.add(value.toString());return cols;
    }
}
