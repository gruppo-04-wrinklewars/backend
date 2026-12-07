package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import jakarta.persistence.*;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Separates scalar catalog lookups from explicit binary reads and audited image mutations. */
@Service
public class CatalogImageService {
    private final EntityManager em;
    public CatalogImageService(EntityManager em){this.em=em;}
    /** Internal response snapshot; never used as a JSON DTO. */
    public record Payload(byte[] bytes,String type,Instant updatedAt) {
        public String sha256(){return digest(bytes);}
        public String etag(){return "\""+sha256()+"\"";}
    }
    private static String digest(byte[] bytes){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 unavailable",ex);}
    }
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Immagine non trovata");}
    private static Payload payload(CardImage row){return row==null?null:new Payload(row.getImageData(),row.getImageType(),row.getUpdatedAt());}
    private static Payload payload(PackImage row){return row==null?null:new Payload(row.getImageData(),row.getImageType(),row.getUpdatedAt());}
    @Transactional(readOnly=true)
    public Payload readCard(int id){Payload p=payload(em.find(CardImage.class,id));if(p==null)throw missing();return p;}
    @Transactional(readOnly=true)
    public Payload readPack(int id){Payload p=payload(em.find(PackImage.class,id));if(p==null)throw missing();return p;}
    // Scalar ID and count projections: never load CardImage/PackImage from a catalog listing.
    public static Set<Integer> cardIds(EntityManager em){return new HashSet<>(em.createQuery("select i.cardId from CardImage i",Integer.class).getResultList());}
    public static String cardPath(int id){return "/api/images/cards/"+id;}
    public static String packPath(int id){return "/api/images/packs/"+id;}
    public static String cardUrl(EntityManager em,int id){return em.createQuery("select count(i.cardId) from CardImage i where i.cardId=:id",Long.class).setParameter("id",id).getSingleResult()>0?cardPath(id):null;}
    public static String packUrl(EntityManager em,int id){return em.createQuery("select count(i.packId) from PackImage i where i.packId=:id",Long.class).setParameter("id",id).getSingleResult()>0?packPath(id):null;}
    private static Map<String,Object> metadata(Payload p){return p==null?Map.of():Map.of("imageType",p.type(),"sizeBytes",p.bytes().length,"sha256",p.sha256(),"updatedAt",p.updatedAt().toString());}
    private static CatalogImageValidator.Validated validate(MultipartFile file){
        CatalogImageValidator.checkSize(file.getSize());
        try{return CatalogImageValidator.validate(file.getBytes(),file.getContentType());}
        catch(IOException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Impossibile leggere l'immagine");}
    }
    // Called only inside the existing authenticated staff service transaction. Parent row locks serialize
    // first inserts, replacements and deletes, even when no image row exists yet.
    static void changeCard(EntityManager em,AuditTrailService audit,int actor,String kind,int subtypeId,MultipartFile file,boolean delete){
        Integer id;
        if("elder_cards".equals(kind)){var c=em.find(ElderCard.class,subtypeId);if(c==null)throw missing();id=c.getCardId();}
        else if("consumable_cards".equals(kind)){var c=em.find(ConsumableCard.class,subtypeId);if(c==null)throw missing();id=c.getCardId();}
        else throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Tipo carta non valido");
        var validated=delete?null:validate(file);
        if(em.find(CardCatalog.class,id,LockModeType.PESSIMISTIC_WRITE)==null)throw missing();
        CatalogImageSeedService.protect(em,"card",id);
        CardImage row=em.find(CardImage.class,id);var before=metadata(payload(row));
        if(delete){if(row==null)return;em.remove(row);em.flush();audit.record(actor,"DELETE","card_images",id.toString(),before,Map.of());return;}
        if(row==null){row=new CardImage(id,validated.data(),validated.type());em.persist(row);}
        else row.replace(validated.data(),validated.type());
        em.flush();audit.record(actor,before.isEmpty()?"CREATE":"UPDATE","card_images",id.toString(),before,metadata(payload(row)));
    }
    static void changePack(EntityManager em,AuditTrailService audit,int actor,int id,MultipartFile file,boolean delete){
        var validated=delete?null:validate(file);
        if(em.find(CardPack.class,id,LockModeType.PESSIMISTIC_WRITE)==null)throw missing();
        CatalogImageSeedService.protect(em,"pack",id);
        PackImage row=em.find(PackImage.class,id);var before=metadata(payload(row));
        if(delete){if(row==null)return;em.remove(row);em.flush();audit.record(actor,"DELETE","pack_images",Integer.toString(id),before,Map.of());return;}
        if(row==null){row=new PackImage(id,validated.data(),validated.type());em.persist(row);}
        else row.replace(validated.data(),validated.type());
        em.flush();audit.record(actor,before.isEmpty()?"CREATE":"UPDATE","pack_images",Integer.toString(id),before,metadata(payload(row)));
    }
}
