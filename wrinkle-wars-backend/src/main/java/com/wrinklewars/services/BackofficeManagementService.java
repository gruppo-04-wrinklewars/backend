package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import jakarta.persistence.*;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Explicit operations only; no generic database writes. */
@Service
public class BackofficeManagementService {
 private final EntityManager em;
 private final AuditTrailService audit;
 private final AccountService accounts;
 private final EconomyService economy;
 private final BackofficeArchiveService archive;
 private final NotificationService notifications;
 private final RememberMeTokenRepository rememberedTokens;
 public BackofficeManagementService(EntityManager em,AuditTrailService audit,AccountService accounts,EconomyService economy,BackofficeArchiveService archive,NotificationService notifications,RememberMeTokenRepository rememberedTokens){this.em=em;this.audit=audit;this.accounts=accounts;this.economy=economy;this.archive=archive;this.notifications=notifications;this.rememberedTokens=rememberedTokens;}
 private static ResponseStatusException bad(String s){return new ResponseStatusException(HttpStatus.BAD_REQUEST,s);}
 private static ResponseStatusException conflict(String s){return new ResponseStatusException(HttpStatus.CONFLICT,s);}
 private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Operazione non autorizzata per questo ruolo");}
 private <T> T get(Class<T> c,int id){T x=em.find(c,id);if(x==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Riferimento non trovato: "+id);return x;}
 private <T> List<T> all(Class<T> c){return em.createQuery("select x from "+c.getSimpleName()+" x",c).getResultList();}
 static int rank(String role){return switch(role.toUpperCase(Locale.ROOT)){case "OWNER"->3;case "ADMIN"->2;case "DEVELOPER"->1;default->0;};}
 private int rank(UserAccount user){return rank(get(Role.class,user.getRoleId()).getName());}
 static boolean mayManage(int actor,int target,boolean self,boolean restricted){return !self&&actor>target&&actor>0&&(!restricted||actor>=2);}
 /** Credits and gifts share the same staff hierarchy, including personal operations. */
 static boolean mayGrantBenefits(int actor,int target,boolean self){return self?actor==target&&actor>=1&&actor<=3:mayManage(actor,target,false,false);}
 private UserAccount requireStaff(UserAccount u){if(!u.isActive()||u.isDeleted()||u.isStaffSetupRequired()||rank(u)<1)throw forbidden();return u;}
 private UserAccount operator(int id){return requireStaff(get(UserAccount.class,id));}
 private UserAccount target(int actor,int id,boolean restricted){UserAccount a=operator(actor);UserAccount u=em.find(UserAccount.class,id,LockModeType.PESSIMISTIC_WRITE);if(u==null||u.isDeleted())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Account non disponibile");if(!mayManage(rank(a),rank(u),actor==id,restricted))throw forbidden();return u;}
 /**
  * Resolves and locks the target account for a credit adjustment or pack gift under the applicable role policy.
  */
 private UserAccount benefitTarget(int actor,int id){
  // For self-benefits acquire the write lock on the first read, before validating staff.
  // Reading the versioned entity first without a lock can fail when upgrading a stale version.
  UserAccount a,u;
  if(actor==id){
   u=em.find(UserAccount.class,id,LockModeType.PESSIMISTIC_WRITE);
   if(u==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Account non disponibile");
   a=requireStaff(u);
  }else{
   a=operator(actor);
   u=em.find(UserAccount.class,id,LockModeType.PESSIMISTIC_WRITE);
  }
  if(u==null||u.isDeleted())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Account non disponibile");
  if(!mayGrantBenefits(rank(a),rank(u),actor==id))throw forbidden();
  return u;
 }
 private static void keys(Map<String,Object> m,String... allowed){if(!Set.of(allowed).containsAll(m.keySet()))throw bad("Campi non consentiti");}
 private static String text(Map<String,Object> m,String key,int max,boolean required){Object raw=m.get(key);if(raw==null&&!required)return null;if(!(raw instanceof String))throw bad("Campo non valido: "+key);String s=((String)raw).strip();if(s.isEmpty()){if(required)throw bad("Campo obbligatorio: "+key);return null;}if(s.length()>max)throw bad("Campo troppo lungo: "+key);return s;}
 static int integer(Map<String,Object> m,String key,int min,int max){try{int n=Integer.parseInt(Objects.toString(m.get(key),""));if(n<min||n>max)throw new IllegalArgumentException();return n;}catch(RuntimeException e){throw bad("Valore intero non valido: "+key);}}
 static String image(Map<String,Object> m){String s=text(m,"imageUrl",500,true);try{URI u=URI.create(s);if(!"https".equalsIgnoreCase(u.getScheme())&& !"http".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IllegalArgumentException();return s;}catch(RuntimeException ex){throw bad("URL immagine HTTP/HTTPS assoluto non valido");}}
 // Deprecated input is accepted for compatibility only; never retrieved or exposed as the active image.
 private static String legacyImage(Map<String,Object> m){return m.get("imageUrl")==null?null:image(m);}
 @Transactional public void cardImage(int actor,String kind,int id,org.springframework.web.multipart.MultipartFile image){operator(actor);CatalogImageService.changeCard(em,audit,actor,kind,id,image,false);}
 @Transactional public void deleteCardImage(int actor,String kind,int id){operator(actor);CatalogImageService.changeCard(em,audit,actor,kind,id,null,true);}
 @Transactional public void packImage(int actor,int id,org.springframework.web.multipart.MultipartFile image){operator(actor);CatalogImageService.changePack(em,audit,actor,id,image,false);}
 @Transactional public void deletePackImage(int actor,int id){operator(actor);CatalogImageService.changePack(em,audit,actor,id,null,true);}
 private static boolean state(Map<String,Object> m){if(!(m.get("active") instanceof Boolean b))throw bad("Stato booleano obbligatorio");return b;}
 private Map<String,Object> saved(Object o){em.flush();return archive.row(o);}
 private Map<String,Object> accountSnapshot(UserAccount u){return Map.of("roleId",u.getRoleId(),"creditBalance",u.getCreditBalance(),"active",u.isActive());}
 /**
  * Changes an account role only when the staff hierarchy permits it.
  */
 @Transactional public Map<String,Object> role(int actor,int id,Map<String,Object> m){keys(m,"roleId");UserAccount u=target(actor,id,true);if(u.isStaffSetupRequired())throw conflict("Completare la configurazione iniziale prima di cambiare ruolo");Role next=get(Role.class,integer(m,"roleId",1,Integer.MAX_VALUE));if(!Set.of("USER","DEVELOPER","ADMIN").contains(next.getName())||rank(next.getName())>=rank(operator(actor)))throw forbidden();var before=accountSnapshot(u);boolean changed=!Objects.equals(u.getRoleId(),next.getId());u.setRoleId(next.getId());u.setUpdatedAt(Instant.now());em.flush();if(changed)rememberedTokens.revokeAll(id);audit.record(actor,"UPDATE","users",String.valueOf(id),before,accountSnapshot(u));return accountSnapshot(u);}
 /**
  * Adjusts account credits with validation, a ledger entry and an audit reason.
  */
 @Transactional public Map<String,Object> credits(int actor,int id,Map<String,Object> m){keys(m,"amount","reason");UserAccount u=benefitTarget(actor,id);int amount=integer(m,"amount",-Integer.MAX_VALUE,Integer.MAX_VALUE);if(amount==0)throw bad("Importo diverso da zero richiesto");String reason=text(m,"reason",255,true);var before=accountSnapshot(u);economy.recordTransaction(u,amount,"STAFF_ADJUSTMENT",null,null,null,reason);var after=new LinkedHashMap<String,Object>(accountSnapshot(u));after.put("reason",reason);audit.record(actor,"UPDATE","users",String.valueOf(id),before,after);return after;}
 /**
  * Changes account activation status under the staff permission rules.
  */
 @Transactional public Map<String,Object> accountState(int actor,int id,Map<String,Object> m){keys(m,"active");UserAccount u=target(actor,id,true);boolean active=state(m);var before=accountSnapshot(u);if(u.isActive()!=active){if(active){u.setActive(true);u.setDeactivatedAt(null);}else accounts.deactivate(u);u.setUpdatedAt(Instant.now());}em.flush();audit.record(actor,"UPDATE","users",String.valueOf(id),before,accountSnapshot(u));return accountSnapshot(u);}
 /**
  * Performs an authorized account deletion.
  */
 @Transactional public void deleteAccount(int actor,int id){UserAccount u=target(actor,id,true);accounts.delete(u);audit.record(actor,"DELETE","users","erased",Map.of(),Map.of());}
 private GameModeConfiguration base(){return all(GameModeConfiguration.class).stream().filter(x->"BASE".equals(x.getName())).findFirst().orElseThrow();}
 private void catalogLock(){em.lock(base(),LockModeType.PESSIMISTIC_WRITE);}
 private List<ElderCard> activeElders(){return all(ElderCard.class).stream().filter(ElderCard::isActive).toList();}
 private void validateConsumables(){em.flush();var pool=all(ConsumableCard.class).stream().filter(ConsumableCard::isActive).collect(Collectors.groupingBy(ConsumableCard::getConsumableCategoryId,Collectors.counting()));for(ConsumablePackContents q:all(ConsumablePackContents.class))if(pool.getOrDefault(q.getConsumableCategoryId(),0L)<q.getQuantity())throw conflict("Il pacchetto consumabili non avrebbe abbastanza carte attive");}
 private void validatePool(){
  em.flush();List<ElderCard> active=activeElders();Map<Integer,Long> pool=active.stream().collect(Collectors.groupingBy(ElderCard::getRarityId,Collectors.counting()));
  for(ElderPackContents q:all(ElderPackContents.class))if(pool.getOrDefault(q.getRarityId(),0L)<q.getQuantity())throw conflict("Ritiro non consentito: un pacchetto già ottenibile non avrebbe abbastanza carte attive");
  List<ElderCard> starter=active.stream().sorted(Comparator.comparingInt(ElderCard::getWeight).thenComparing(ElderCard::getCardId)).limit(15).toList();
  if(starter.size()!=15||starter.stream().mapToInt(ElderCard::getWeight).sum()>165||starter.stream().collect(Collectors.groupingBy(ElderCard::getFactionId,Collectors.counting())).values().stream().anyMatch(n->n>7))throw conflict("Il mazzo iniziale non sarebbe valido");
  for(var r:starter.stream().collect(Collectors.groupingBy(ElderCard::getRarityId,Collectors.counting())).entrySet()){Short max=get(RarityCatalog.class,r.getKey()).getMaxCardsPerDeck();if(max!=null&&r.getValue()>max)throw conflict("Il mazzo iniziale supererebbe il limite di rarità");}
 }
 /**
  * Validates and creates a catalog card with its associated type-specific data.
  */
 @Transactional public Map<String,Object> createCard(int actor,String kind,Map<String,Object> m){operator(actor);catalogLock();boolean elder="elder_cards".equals(kind);if(!elder&&!"consumable_cards".equals(kind))throw bad("Tipo carta non valido");if(elder)keys(m,"name","nickname","description","imageUrl","factionId","rarityId","atk","hp","noteTypeId","note","active");else keys(m,"name","nickname","description","imageUrl","categoryId","effectCode","effectText","noteTypeId","note","active");String name=text(m,"name",100,true);if(all(CardCatalog.class).stream().anyMatch(c->c.getName().equalsIgnoreCase(name)))throw conflict("Nome carta già presente");String img=legacyImage(m),desc=text(m,"description",8000,false),nick=text(m,"nickname",150,false),note=text(m,"note",8000,false);Integer noteId=null;if(note!=null)noteId=get(NoteType.class,integer(m,"noteTypeId",1,Integer.MAX_VALUE)).getId();else if(m.get("noteTypeId")!=null&&!Objects.toString(m.get("noteTypeId"),"").isBlank())throw bad("Inserire il testo della nota");
  int type=all(CardType.class).stream().filter(t->t.getName().equals(elder?"ELDER":"CONSUMABLE")).findFirst().orElseThrow().getId();CardCatalog c=new CardCatalog(name,nick,desc,img,type,noteId,note);em.persist(c);em.flush();Object subtype;
  if(elder){int faction=get(FactionCatalog.class,integer(m,"factionId",1,Integer.MAX_VALUE)).getId();RarityCatalog r=get(RarityCatalog.class,integer(m,"rarityId",1,Integer.MAX_VALUE));int atk=integer(m,"atk",r.getAtkMin(),r.getAtkMax()),hp=integer(m,"hp",r.getHpMin(),r.getHpMax());subtype=new ElderCard(c.getId(),faction,r.getId(),(short)atk,(short)hp);}
  else{ConsumableCard x=new ConsumableCard();x.setCardId(c.getId());x.setConsumableCategoryId(get(ConsumableCategory.class,integer(m,"categoryId",1,Integer.MAX_VALUE)).getId());String code=text(m,"effectCode",80,true).toUpperCase(Locale.ROOT);if(!code.matches("[A-Z0-9_]+"))throw bad("Codice effetto: lettere, numeri e underscore");if(all(ConsumableCard.class).stream().anyMatch(v->v.getEffectCode().equalsIgnoreCase(code)))throw conflict("Codice effetto già presente");x.setEffectCode(code);x.setEffectText(text(m,"effectText",8000,true));subtype=x;}
  if(m.containsKey("active")){if(subtype instanceof ElderCard e)e.setActive(state(m));else ((ConsumableCard)subtype).setActive(state(m));}
  em.persist(subtype);em.flush();if(elder)validatePool();else validateConsumables();var result=new LinkedHashMap<>(archive.row(c));result.putAll(archive.row(subtype));audit.record(actor,"CREATE",kind,Objects.toString(result.get("id")),Map.of(),result);return result;
 }
 /**
  * Updates permitted card attributes without replacing the catalog identity.
  */
 @Transactional public Map<String,Object> cardEdit(int actor,String kind,int id,Map<String,Object> m){operator(actor);catalogLock();keys(m,"active","imageUrl","description");Object bean;Integer cardId; if("elder_cards".equals(kind)){ElderCard c=get(ElderCard.class,id);bean=c;cardId=c.getCardId();}else if("consumable_cards".equals(kind)){ConsumableCard c=get(ConsumableCard.class,id);bean=c;cardId=c.getCardId();}else throw bad("Tipo carta non valido");CardCatalog c=get(CardCatalog.class,cardId);var before=new LinkedHashMap<>(archive.row(bean));before.put("imageUrl",CatalogImageService.cardUrl(em,cardId));before.put("description",c.getDescription());if(m.containsKey("active")){boolean active=state(m);if(bean instanceof ElderCard e)e.setActive(active);else ((ConsumableCard)bean).setActive(active);}if(m.containsKey("imageUrl"))c.setImageUrl(legacyImage(m));if(m.containsKey("description"))c.setDescription(text(m,"description",8000,false));c.setUpdatedAt(Instant.now());if(bean instanceof ElderCard)validatePool();else validateConsumables();var after=new LinkedHashMap<>(saved(bean));after.put("imageUrl",CatalogImageService.cardUrl(em,cardId));after.put("description",c.getDescription());audit.record(actor,"UPDATE",kind,String.valueOf(id),before,after);return after;}
 /**
  * Validates and creates a pack definition and its configured content.
  */
 @Transactional public Map<String,Object> createPack(int actor,Map<String,Object> m){operator(actor);catalogLock();keys(m,"name","displayName","description","imageUrl","priceCredits","mode","quantities","active");String name=text(m,"name",100,true).toUpperCase(Locale.ROOT);if(!name.matches("[A-Z0-9_]+"))throw bad("Codice pacchetto: lettere, numeri e underscore");if(all(CardPack.class).stream().anyMatch(p->p.getName().equalsIgnoreCase(name)))throw conflict("Pacchetto già presente");String mode=text(m,"mode",30,true);boolean elder="BASE".equals(mode);if(!elder&&!"AILMENTS".equals(mode))throw bad("Modalità non valida");int modeId=all(GameModeConfiguration.class).stream().filter(x->mode.equals(x.getName())).findFirst().orElseThrow().getId();if(!(m.get("quantities") instanceof Map<?,?> raw)||raw.isEmpty())throw bad("Composizione obbligatoria");Map<Integer,Integer> quantities=new LinkedHashMap<>();int total=0;for(var q:raw.entrySet()){if(q.getKey()==null||q.getValue()==null)throw bad("Composizione non valida");int k=integer(Map.of("key",q.getKey()),"key",1,Integer.MAX_VALUE);int n=integer(Map.of("qty",q.getValue()),"qty",0,5);if(n==0)continue;if(quantities.put(k,n)!=null)throw bad("Composizione duplicata");if(elder)get(RarityCatalog.class,k);else get(ConsumableCategory.class,k);total+=n;}if(total!=(elder?5:3))throw bad(elder?"Il pacchetto Base deve contenere 5 carte":"Il pacchetto consumabili deve contenere 3 carte");CardPack p=new CardPack(name,text(m,"description",8000,false),integer(m,"priceCredits",0,Integer.MAX_VALUE),modeId);p.setImageUrl(legacyImage(m));p.setDisplayName(text(m,"displayName",100,false));if(m.containsKey("active"))p.setActive(state(m));em.persist(p);em.flush();for(var q:quantities.entrySet()){if(elder)em.persist(new ElderPackContents(p.getId(),q.getKey(),q.getValue().shortValue()));else{ConsumablePackContents x=new ConsumablePackContents();x.setPackId(p.getId());x.setConsumableCategoryId(q.getKey());x.setQuantity(q.getValue().shortValue());em.persist(x);}}if(elder)validatePool();else validateConsumables();var after=new LinkedHashMap<>(saved(p));after.put("quantities",quantities);audit.record(actor,"CREATE","card_packs",String.valueOf(p.getId()),Map.of(),after);return after;}
 /**
  * Updates permitted pack attributes and checks the resulting card pool.
  */
 @Transactional public Map<String,Object> packEdit(int actor,int id,Map<String,Object> m){operator(actor);catalogLock();keys(m,"active","imageUrl","description","priceCredits");CardPack p=get(CardPack.class,id);var before=archive.row(p);if(m.containsKey("active"))p.setActive(state(m));if(m.containsKey("imageUrl"))p.setImageUrl(legacyImage(m));if(m.containsKey("description"))p.setDescription(text(m,"description",8000,false));if(m.containsKey("priceCredits"))p.setPriceCredits(integer(m,"priceCredits",0,Integer.MAX_VALUE));p.setUpdatedAt(Instant.now());var after=saved(p);audit.record(actor,"UPDATE","card_packs",String.valueOf(id),before,after);return after;}
 /**
  * Assigns an eligible active pack without charging the recipient and records the administrative operation.
  */
 @Transactional public void gift(int actor,int id,Map<String,Object> m){keys(m,"packId","reason");UserAccount u=benefitTarget(actor,id);if(!u.isActive())throw conflict("Account disattivato");catalogLock();CardPack p=get(CardPack.class,integer(m,"packId",1,Integer.MAX_VALUE));if(!p.isActive()||!p.getGameModeId().equals(base().getId()))throw conflict("Pacchetto non disponibile");String reason=text(m,"reason",255,true);PackPurchase purchase=new PackPurchase(id,p.getId(),0);em.persist(purchase);em.flush();audit.record(actor,"CREATE","pack_purchases",String.valueOf(purchase.getId()),Map.of(),Map.of("userId",id,"packId",p.getId(),"reason",reason));}
 static String faqGroup(Map<String,Object> m){String group=text(m,"group",255,true);String[] parts=group.split("\\s*\\|\\s*",-1);if(parts.length!=3||Arrays.stream(parts).anyMatch(String::isBlank))throw bad("Indicare sezione, sottosezione e argomento");String canonical=String.join(" | ",Arrays.stream(parts).map(String::strip).toList());if(canonical.length()>255||Arrays.stream(parts).map(String::strip).anyMatch(x->x.length()>80))throw bad("Categoria FAQ troppo lunga");return canonical;}
 /**
  * Validates and persists administrative public content changes.
  */
 @Transactional public Map<String,Object> publication(int actor,Integer id,Map<String,Object> m){operator(actor);keys(m,"kind","title","content","group","publishAt","expireAt");String kind=text(m,"kind",20,true);if(!Set.of("faq","annuncio").contains(kind))throw bad("Tipo non valido");String title=text(m,"title",255,true),content=text(m,"content",8000,true);StaticPage page;Map<String,Object> before=Map.of();if(id==null){page=new StaticPage(kind+"-"+UUID.randomUUID(),title,content);em.persist(page);}else{page=get(StaticPage.class,id);if(!page.getSlug().startsWith(kind+"-"))throw forbidden();before=archive.row(page);page.setTitle(title);page.setContent(content);page.setUpdatedAt(Instant.now());}if(m.containsKey("group")){if(!"faq".equals(kind))throw bad("Le categorie sono riservate alle FAQ");page.setMetaDescription(faqGroup(m));}if(m.containsKey("publishAt")||m.containsKey("expireAt")){if(!"annuncio".equals(kind))throw bad("Date riservate agli annunci");Instant start=m.containsKey("publishAt")?PublicationWindow.parse(m.get("publishAt")):page.getPublishAt();Instant end=m.containsKey("expireAt")?PublicationWindow.parse(m.get("expireAt")):page.getExpireAt();PublicationWindow.validate(start,end,page.getCreatedAt());page.setPublishAt(start);page.setExpireAt(end);}var after=saved(page);audit.record(actor,id==null?"CREATE":"UPDATE","static_pages",String.valueOf(page.getId()),before,after);if("annuncio".equals(kind))notifications.publishAnnouncement(page.getId());return after;}
 /**
  * Withdraws public content from publication.
  */
 @Transactional public void withdrawPublication(int actor,int id){operator(actor);StaticPage p=get(StaticPage.class,id);if(!p.getSlug().startsWith("faq-")&&!p.getSlug().startsWith("annuncio-"))throw forbidden();var before=archive.row(p);em.remove(p);em.flush();audit.record(actor,"DELETE","static_pages",String.valueOf(id),before,Map.of());}
}
