package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** Stable administrative HTTP contracts. Dynamic archive rows remain field-name keyed maps. */
public final class BackofficeApiContracts {
    private BackofficeApiContracts() {}
    private static int i(Map<?,?> r,String k){return ((Number)r.get(k)).intValue();}
    private static long l(Map<?,?> r,String k){return ((Number)r.get(k)).longValue();}
    private static Integer ni(Map<?,?> r,String k){return r.get(k)==null?null:i(r,k);}
    private static String t(Map<?,?> r,String k){return (String)r.get(k);}
    private static boolean b(Map<?,?> r,String k){return (Boolean)r.get(k);}
    private static Instant date(Map<?,?> r,String k){Object v=r.get(k);return v==null?null:v instanceof Instant a?a:Instant.parse(v.toString());}
    private static List<?> list(Map<?,?> r,String k){return (List<?>)r.get(k);}
    @SuppressWarnings("unchecked") private static Map<String,Object> row(Object v){return (Map<String,Object>)v;}
    public record BackofficeMe(Integer id,@Schema(allowableValues={"OWNER","ADMIN","DEVELOPER"}) String role,String username) {}
    public record StatisticsDay(@JsonFormat(shape=JsonFormat.Shape.STRING) LocalDate date,long newUsers,long battles,long paidPacks) {
        static StatisticsDay from(Map<?,?> r){return new StatisticsDay(LocalDate.parse(t(r,"date")),l(r,"newUsers"),l(r,"battles"),l(r,"paidPacks"));}
    }
    public record BackofficeDashboard(long users,long cards,long packs,long challenges,long trades,long tickets,long audit,
        long onlineUsers,long activeUsers,long runningBattles,List<StatisticsDay> days,long newUsersToday,long battlesToday,long paidPacksToday) {
        public static BackofficeDashboard from(Map<String,Object> r){return new BackofficeDashboard(l(r,"users"),l(r,"cards"),l(r,"packs"),l(r,"challenges"),l(r,"trades"),l(r,"tickets"),l(r,"audit"),l(r,"onlineUsers"),l(r,"activeUsers"),l(r,"runningBattles"),list(r,"days").stream().map(x->StatisticsDay.from(row(x))).toList(),l(r,"newUsersToday"),l(r,"battlesToday"),l(r,"paidPacksToday"));}
    }
    public record ArchiveField(String name,@Schema(allowableValues={"text","number","boolean","date"}) String type,boolean primaryKey,boolean required,int maxLength,boolean editable,boolean assignedId) {
        static ArchiveField from(Map<?,?> r){return new ArchiveField(t(r,"name"),t(r,"type"),b(r,"primaryKey"),b(r,"required"),i(r,"maxLength"),b(r,"editable"),b(r,"assignedId"));}
    }
    /** These derived fields are not editable columns. Some are conditional on table/row type. */
    public record ArchiveComputedField(String name,@Schema(allowableValues={"text","boolean"}) String type,boolean nullable,boolean optional,String description) {}
    public record ArchiveTable(String name,List<ArchiveField> fields,boolean readOnly,boolean allowCreate,boolean allowDelete,List<ArchiveComputedField> computedFields) {
        public static ArchiveTable from(Map<String,Object> r){String name=t(r,"name");var extra=new ArrayList<ArchiveComputedField>();
            extra.add(new ArchiveComputedField("__canManage","boolean",false,false,"Existing permission hint; not authorization"));
            if("users".equals(name)){
                extra.add(new ArchiveComputedField("role","text",false,false,"OWNER, ADMIN, DEVELOPER or USER"));
                extra.add(new ArchiveComputedField("__canAdjustCredits","boolean",false,false,"Existing credit permission hint"));
                extra.add(new ArchiveComputedField("__canGift","boolean",false,false,"Existing gift permission hint"));
            }
            if(Set.of("elder_cards","consumable_cards").contains(name)){
                extra.add(new ArchiveComputedField("name","text",false,true,"Global card model name"));
                extra.add(new ArchiveComputedField("imageUrl","text",true,true,"Global card model image URL"));
                extra.add(new ArchiveComputedField("description","text",true,true,"Global card model description"));
            }
            if("static_pages".equals(name))extra.add(new ArchiveComputedField("publicationStatus","text",false,true,"Announcements only: PROGRAMMATO, PUBBLICATO, SCADUTO"));
            return new ArchiveTable(name,list(r,"fields").stream().map(x->ArchiveField.from(row(x))).toList(),b(r,"readOnly"),b(r,"allowCreate"),b(r,"allowDelete"),List.copyOf(extra));
        }
    }
    public record ArchivePage(@Schema(description="Dynamic rows: use /api/backoffice/tables fields and computedFields; keys depend on table. Values are scalar JSON or null.") List<Map<String,Object>> items,int page,int size,long total,long totalPages) {
        public static ArchivePage from(Map<String,Object> r){return new ArchivePage(list(r,"items").stream().map(BackofficeApiContracts::row).toList(),i(r,"page"),i(r,"size"),l(r,"total"),l(r,"totalPages"));}
    }
    public record BackofficeTicketReply(Long id,Integer authorId,String text,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt) {}
    public record BackofficeTicket(Long id,@Schema(allowableValues={"CONTACT","SUPPORT"}) String type,String subject,String message,
        @Schema(allowableValues={"OPENED","IN_PROGRESS","RESOLVED","CLOSED"}) String status,String email,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,List<BackofficeTicketReply> replies) {}
    public record BackofficeTicketPage(List<BackofficeTicket> items,int page,int size,long total,int totalPages) {}
    public record TicketMutation(Long id,@Schema(allowableValues={"OPENED","IN_PROGRESS","RESOLVED","CLOSED"}) String status) {}
    /** Strict ticket reply input: only a literal JSON string is accepted. */
    public record TicketReplyRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED,description="Reply text, 2 to 8000 characters after stripping") String message) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static TicketReplyRequest read(Map<String,Object> raw){BackofficeApiContracts.supplied(raw,"message");return new TicketReplyRequest(textInput(raw.get("message")));}
    }
    /** Strict ticket status input; allowed values are validated by the controller. */
    public record TicketStatusRequest(@Schema(allowableValues={"OPENED","IN_PROGRESS","RESOLVED","CLOSED"},requiredMode=Schema.RequiredMode.REQUIRED) String status) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static TicketStatusRequest read(Map<String,Object> raw){BackofficeApiContracts.supplied(raw,"status");return new TicketStatusRequest(textInput(raw.get("status")));}
    }
    public record AuditItem(Long id,Integer actor,String action,String table,String record,String details,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant date) {
        static AuditItem from(Map<String,Object> r){return new AuditItem(l(r,"id"),ni(r,"actor"),t(r,"action"),t(r,"table"),t(r,"record"),t(r,"details"),BackofficeApiContracts.date(r,"date"));}
    }
    public record AuditPage(List<AuditItem> items,int page,int size,long total,int totalPages) {
        public static AuditPage from(Map<String,Object> r){return new AuditPage(list(r,"items").stream().map(x->AuditItem.from(row(x))).toList(),i(r,"page"),i(r,"size"),l(r,"total"),i(r,"totalPages"));}
    }
    public record AccountMutation(Integer roleId,int creditBalance,boolean active) {
        public static AccountMutation from(Map<String,Object> r){return new AccountMutation(i(r,"roleId"),i(r,"creditBalance"),b(r,"active"));}
    }
    public record CreditMutation(Integer roleId,int creditBalance,boolean active,String reason) {
        public static CreditMutation from(Map<String,Object> r){return new CreditMutation(i(r,"roleId"),i(r,"creditBalance"),b(r,"active"),t(r,"reason"));}
    }
    @Schema(oneOf={ElderCreated.class,ConsumableCreated.class})
    public sealed interface CardCreated permits ElderCreated,ConsumableCreated {
        public static CardCreated from(String kind,Map<String,Object> r){return "elder_cards".equals(kind)?ElderCreated.from(r):ConsumableCreated.from(r);}
    }
    @Schema(oneOf={ElderEdited.class,ConsumableEdited.class})
    public sealed interface CardEdited permits ElderEdited,ConsumableEdited {
        public static CardEdited from(String kind,Map<String,Object> r){return "elder_cards".equals(kind)?ElderEdited.from(r):ConsumableEdited.from(r);}
    }
    public record ElderCreated(Integer id,Integer cardId,boolean active,String name,@Schema(nullable=true) String nickname,@Schema(nullable=true) String description,@Schema(nullable=true) String imageUrl,Integer cardTypeId,@Schema(nullable=true) Integer noteTypeId,@Schema(nullable=true) String note,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant updatedAt,Integer factionId,Integer rarityId,int atk,int hp,@Schema(nullable=true) Integer weight) implements CardCreated {
        public static ElderCreated from(Map<String,Object> r){return new ElderCreated(ni(r,"id"),ni(r,"cardId"),b(r,"active"),t(r,"name"),t(r,"nickname"),t(r,"description"),t(r,"imageUrl"),ni(r,"cardTypeId"),ni(r,"noteTypeId"),t(r,"note"),date(r,"createdAt"),date(r,"updatedAt"),ni(r,"factionId"),ni(r,"rarityId"),i(r,"atk"),i(r,"hp"),ni(r,"weight"));}
    }
    public record ConsumableCreated(Integer id,Integer cardId,boolean active,String name,@Schema(nullable=true) String nickname,@Schema(nullable=true) String description,@Schema(nullable=true) String imageUrl,Integer cardTypeId,@Schema(nullable=true) Integer noteTypeId,@Schema(nullable=true) String note,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant updatedAt,Integer consumableCategoryId,String effectCode,String effectText) implements CardCreated {
        public static ConsumableCreated from(Map<String,Object> r){return new ConsumableCreated(ni(r,"id"),ni(r,"cardId"),b(r,"active"),t(r,"name"),t(r,"nickname"),t(r,"description"),t(r,"imageUrl"),ni(r,"cardTypeId"),ni(r,"noteTypeId"),t(r,"note"),date(r,"createdAt"),date(r,"updatedAt"),ni(r,"consumableCategoryId"),t(r,"effectCode"),t(r,"effectText"));}
    }
    public record ElderEdited(Integer id,Integer cardId,boolean active,Integer factionId,Integer rarityId,int atk,int hp,@Schema(nullable=true) Integer weight,@Schema(nullable=true) String imageUrl,@Schema(nullable=true) String description) implements CardEdited {
        public static ElderEdited from(Map<String,Object> r){return new ElderEdited(ni(r,"id"),ni(r,"cardId"),b(r,"active"),ni(r,"factionId"),ni(r,"rarityId"),i(r,"atk"),i(r,"hp"),ni(r,"weight"),t(r,"imageUrl"),t(r,"description"));}
    }
    public record ConsumableEdited(Integer id,Integer cardId,boolean active,Integer consumableCategoryId,String effectCode,String effectText,@Schema(nullable=true) String imageUrl,@Schema(nullable=true) String description) implements CardEdited {
        public static ConsumableEdited from(Map<String,Object> r){return new ConsumableEdited(ni(r,"id"),ni(r,"cardId"),b(r,"active"),ni(r,"consumableCategoryId"),t(r,"effectCode"),t(r,"effectText"),t(r,"imageUrl"),t(r,"description"));}
    }
    public record PackCreated(Integer id,String name,@Schema(nullable=true) String displayName,@Schema(nullable=true) String description,@Schema(nullable=true) String imageUrl,int priceCredits,Integer gameModeId,boolean active,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant updatedAt,@Schema(description="Keys are rarity IDs (BASE) or category IDs (AILMENTS)") Map<Integer,Integer> quantities) {
        public static PackCreated from(Map<String,Object> r){return new PackCreated(ni(r,"id"),t(r,"name"),t(r,"displayName"),t(r,"description"),t(r,"imageUrl"),i(r,"priceCredits"),ni(r,"gameModeId"),b(r,"active"),date(r,"createdAt"),date(r,"updatedAt"),BackofficeApiContracts.quantities(r,"quantities"));}
    }
    public record PackEdited(Integer id,String name,@Schema(nullable=true) String displayName,@Schema(nullable=true) String description,@Schema(nullable=true) String imageUrl,int priceCredits,Integer gameModeId,boolean active,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant updatedAt) {
        public static PackEdited from(Map<String,Object> r){return new PackEdited(ni(r,"id"),t(r,"name"),t(r,"displayName"),t(r,"description"),t(r,"imageUrl"),i(r,"priceCredits"),ni(r,"gameModeId"),b(r,"active"),date(r,"createdAt"),date(r,"updatedAt"));}
    }
    public record PublicationMutation(Integer id,String slug,String title,String content,@Schema(nullable=true) String metaDescription,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant updatedAt,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant publishAt,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant expireAt) {
        public static PublicationMutation from(Map<String,Object> r){return new PublicationMutation(ni(r,"id"),t(r,"slug"),t(r,"title"),t(r,"content"),t(r,"metaDescription"),date(r,"createdAt"),date(r,"updatedAt"),date(r,"publishAt"),date(r,"expireAt"));}
    }
    @SuppressWarnings("unchecked") private static Map<Integer,Integer> quantities(Map<?,?> r,String k){return (Map<Integer,Integer>)r.get(k);}

    // Keep presence separately: omitting a patch field is not the same as explicit null.
    // Strict readers avoid Jackson coercion of strings to booleans or fractions to integers.
    private static Set<String> supplied(Map<String,Object> raw,String... allowed){
        if(!Set.of(allowed).containsAll(raw.keySet()))throw new IllegalArgumentException("Campi non consentiti");
        return Set.copyOf(raw.keySet());
    }
    private static String textInput(Object raw){if(raw==null||raw instanceof String)return (String)raw;throw new IllegalArgumentException("Expected a JSON string");}
    private static Boolean boolInput(Object raw){if(raw==null||raw instanceof Boolean)return (Boolean)raw;throw new IllegalArgumentException("Expected a JSON boolean");}
    private static Integer intInput(Object raw){return raw==null?null:Integer.valueOf(raw.toString());}
    private static Map<String,Integer> quantitiesInput(Object raw){
        if(raw==null)return null;if(!(raw instanceof Map<?,?> m))throw new IllegalArgumentException("Expected an object");
        Map<String,Integer> result=new LinkedHashMap<>();m.forEach((k,v)->{if(!(k instanceof String))throw new IllegalArgumentException("Expected string key");result.put((String)k,intInput(v));});return result;
    }
    private static Map<String,Object> values(Set<String> supplied,Object... pairs){
        Map<String,Object> result=new LinkedHashMap<>();for(int k=0;k<pairs.length;k+=2)if(supplied.contains(pairs[k]))result.put((String)pairs[k],pairs[k+1]);return result;
    }
    public record RoleRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Integer roleId,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static RoleRequest read(Map<String,Object> raw){return new RoleRequest(intInput(raw.get("roleId")),BackofficeApiContracts.supplied(raw,"roleId"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"roleId",roleId);}
    }
    public record CreditRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Integer amount,@Schema(requiredMode=Schema.RequiredMode.REQUIRED) String reason,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static CreditRequest read(Map<String,Object> raw){return new CreditRequest(intInput(raw.get("amount")),textInput(raw.get("reason")),BackofficeApiContracts.supplied(raw,"amount","reason"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"amount",amount,"reason",reason);}
    }
    public record AccountStateRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Boolean active,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static AccountStateRequest read(Map<String,Object> raw){return new AccountStateRequest(boolInput(raw.get("active")),BackofficeApiContracts.supplied(raw,"active"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"active",active);}
    }
    public record GiftRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Integer packId,@Schema(requiredMode=Schema.RequiredMode.REQUIRED) String reason,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static GiftRequest read(Map<String,Object> raw){return new GiftRequest(intInput(raw.get("packId")),textInput(raw.get("reason")),BackofficeApiContracts.supplied(raw,"packId","reason"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"packId",packId,"reason",reason);}
    }
    public record CardCreateRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) String name,@Schema(nullable=true) String nickname,@Schema(nullable=true) String description,@Schema(nullable=true,description="Deprecated legacy URL; optional and not served. Upload image separately.",deprecated=true) String imageUrl,Integer factionId,Integer rarityId,Integer atk,Integer hp,Integer categoryId,String effectCode,String effectText,@Schema(nullable=true) Integer noteTypeId,@Schema(nullable=true) String note,Boolean active,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static CardCreateRequest read(Map<String,Object> raw){return new CardCreateRequest(textInput(raw.get("name")),textInput(raw.get("nickname")),textInput(raw.get("description")),textInput(raw.get("imageUrl")),intInput(raw.get("factionId")),intInput(raw.get("rarityId")),intInput(raw.get("atk")),intInput(raw.get("hp")),intInput(raw.get("categoryId")),textInput(raw.get("effectCode")),textInput(raw.get("effectText")),intInput(raw.get("noteTypeId")),textInput(raw.get("note")),boolInput(raw.get("active")),BackofficeApiContracts.supplied(raw,"name","nickname","description","imageUrl","factionId","rarityId","atk","hp","categoryId","effectCode","effectText","noteTypeId","note","active"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"name",name,"nickname",nickname,"description",description,"imageUrl",imageUrl,"factionId",factionId,"rarityId",rarityId,"atk",atk,"hp",hp,"categoryId",categoryId,"effectCode",effectCode,"effectText",effectText,"noteTypeId",noteTypeId,"note",note,"active",active);}
    }
    public record CardEditRequest(Boolean active,@Schema(nullable=true,deprecated=true,description="Legacy URL only; use the image endpoint") String imageUrl,@Schema(nullable=true) String description,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static CardEditRequest read(Map<String,Object> raw){return new CardEditRequest(boolInput(raw.get("active")),textInput(raw.get("imageUrl")),textInput(raw.get("description")),BackofficeApiContracts.supplied(raw,"active","imageUrl","description"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"active",active,"imageUrl",imageUrl,"description",description);}
    }
    public record PackCreateRequest(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) String name,@Schema(nullable=true) String displayName,@Schema(nullable=true) String description,@Schema(nullable=true,description="Deprecated legacy URL; optional and not served. Upload image separately.",deprecated=true) String imageUrl,@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Integer priceCredits,@Schema(allowableValues={"BASE","AILMENTS"},requiredMode=Schema.RequiredMode.REQUIRED) String mode,@Schema(description="Positive rarity/category ID string keys; quantities 0 to 5; total 5 BASE or 3 AILMENTS",requiredMode=Schema.RequiredMode.REQUIRED) Map<String,Integer> quantities,Boolean active,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static PackCreateRequest read(Map<String,Object> raw){return new PackCreateRequest(textInput(raw.get("name")),textInput(raw.get("displayName")),textInput(raw.get("description")),textInput(raw.get("imageUrl")),intInput(raw.get("priceCredits")),textInput(raw.get("mode")),quantitiesInput(raw.get("quantities")),boolInput(raw.get("active")),BackofficeApiContracts.supplied(raw,"name","displayName","description","imageUrl","priceCredits","mode","quantities","active"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"name",name,"displayName",displayName,"description",description,"imageUrl",imageUrl,"priceCredits",priceCredits,"mode",mode,"quantities",quantities,"active",active);}
    }
    public record PackEditRequest(Boolean active,@Schema(nullable=true,deprecated=true,description="Legacy URL only; use the image endpoint") String imageUrl,@Schema(nullable=true) String description,Integer priceCredits,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static PackEditRequest read(Map<String,Object> raw){return new PackEditRequest(boolInput(raw.get("active")),textInput(raw.get("imageUrl")),textInput(raw.get("description")),intInput(raw.get("priceCredits")),BackofficeApiContracts.supplied(raw,"active","imageUrl","description","priceCredits"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"active",active,"imageUrl",imageUrl,"description",description,"priceCredits",priceCredits);}
    }
    public record PublicationRequest(@Schema(allowableValues={"faq","annuncio"},requiredMode=Schema.RequiredMode.REQUIRED) String kind,@Schema(requiredMode=Schema.RequiredMode.REQUIRED) String title,@Schema(requiredMode=Schema.RequiredMode.REQUIRED) String content,String group,@Schema(format="date-time",nullable=true) String publishAt,@Schema(format="date-time",nullable=true) String expireAt,@JsonIgnore @Schema(hidden=true) Set<String> supplied) {
        @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
        public static PublicationRequest read(Map<String,Object> raw){return new PublicationRequest(textInput(raw.get("kind")),textInput(raw.get("title")),textInput(raw.get("content")),textInput(raw.get("group")),textInput(raw.get("publishAt")),textInput(raw.get("expireAt")),BackofficeApiContracts.supplied(raw,"kind","title","content","group","publishAt","expireAt"));}
        @JsonIgnore @Schema(hidden=true) public Map<String,Object> values(){return BackofficeApiContracts.values(supplied,"kind",kind,"title",title,"content",content,"group",group,"publishAt",publishAt,"expireAt",expireAt);}
    }
}
