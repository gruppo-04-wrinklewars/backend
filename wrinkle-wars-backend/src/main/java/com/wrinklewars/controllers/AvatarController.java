package com.wrinklewars.controllers;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

/** Authenticated avatar retrieval, validated own-profile upload and removal. */
@RestController @RequestMapping("/api")
public class AvatarController {
    private final SessionIdentityService identity;
    private final UserAccountRepository users;
    public AvatarController(SessionIdentityService identity,UserAccountRepository users){this.identity=identity;this.users=users;}

    /** Read the authenticated account's avatar, with private conditional caching. */
    @Operation(summary="Read own avatar",description="Authentication required; revalidate before reuse.",responses={
        @ApiResponse(responseCode="200",description="Avatar image",content={@Content(mediaType="image/png",schema=@Schema(type="string",format="binary")),@Content(mediaType="image/jpeg",schema=@Schema(type="string",format="binary"))}),
        @ApiResponse(responseCode="304",description="Unchanged"),@ApiResponse(responseCode="404",description="Avatar missing")})
    @GetMapping("/profile/avatar") public ResponseEntity<byte[]> get(HttpServletRequest req,WebRequest cacheRequest) {
        return response(identity.require(req),cacheRequest);
    }

    /** The target must satisfy the same visibility predicate as player lookup, even for conditional GET. */
    @Operation(summary="Read a visible user's avatar",description="Authentication required. Only active, non-deleted accounts with completed onboarding are visible.",responses={
        @ApiResponse(responseCode="200",description="Avatar image",content={@Content(mediaType="image/png",schema=@Schema(type="string",format="binary")),@Content(mediaType="image/jpeg",schema=@Schema(type="string",format="binary"))}),
        @ApiResponse(responseCode="304",description="Unchanged"),@ApiResponse(responseCode="404",description="Account unavailable or avatar missing")})
    @GetMapping("/users/{id}/avatar") public ResponseEntity<byte[]> other(@PathVariable Integer id,HttpServletRequest req,WebRequest cacheRequest) {
        identity.require(req);
        var target=users.findById(id).filter(u->u.isActive()&&!u.isDeleted()&&!u.isStaffSetupRequired()).orElseThrow(AvatarController::missing);
        return response(target,cacheRequest);
    }
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Avatar non disponibile");}
    private static ResponseEntity<byte[]> response(UserAccount user,WebRequest request) {
        byte[] bytes=user.getAvatarData();String type=user.getAvatarType();
        if(bytes==null||bytes.length==0||type==null||!Set.of("image/png","image/jpeg").contains(type))throw missing();
        // Evaluate preconditions only after current authentication, target visibility and image existence.
        String etag=etag(type,bytes);String cache="private, no-cache";
        // A remembered-device restoration can already have emitted credentials. Preserve its no-store policy.
        if(request instanceof ServletWebRequest servlet&&servlet.getResponse()!=null&&
            "no-store".equals(servlet.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)))cache+=", no-store";
        if(request.checkNotModified(etag)){
            int status=request instanceof ServletWebRequest servlet&&servlet.getResponse()!=null?servlet.getResponse().getStatus():304;
            return ResponseEntity.status(status==412?412:304).eTag(etag).header(HttpHeaders.CACHE_CONTROL,cache).varyBy(HttpHeaders.COOKIE).build();
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).eTag(etag).header(HttpHeaders.CACHE_CONTROL,cache).varyBy(HttpHeaders.COOKIE)
            .header("X-Content-Type-Options","nosniff").body(bytes);
    }
    private static String etag(String type,byte[] bytes){
        try{var digest=MessageDigest.getInstance("SHA-256");digest.update(type.getBytes(StandardCharsets.US_ASCII));digest.update((byte)0);return "\""+HexFormat.of().formatHex(digest.digest(bytes))+"\"";}
        catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 unavailable",ex);}
    }
    /** Store a timestamp at PostgreSQL microsecond precision, advancing even for rapid successive changes. */
    private static Instant nextTimestamp(UserAccount user){
        Instant now=Instant.now().truncatedTo(ChronoUnit.MICROS),old=user.getAvatarUpdatedAt();
        return old!=null&&!now.isAfter(old)?old.truncatedTo(ChronoUnit.MICROS).plus(1,ChronoUnit.MICROS):now;
    }
    /** Existing timestamp-only upload response, expressed as a typed wire contract. */
    public record AvatarUpdatedResponse(@Schema(type="string",format="date-time") String avatarUpdatedAt) {}

    /** Upload only the current account's avatar, preserving the existing response and 2 MiB limit. */
    @Operation(summary="Upload own avatar",description="CSRF required. Multipart avatar, PNG or JPEG up to 2 MiB; re-encoded as PNG, max 512 pixels.")
    @PostMapping(value="/profile/avatar",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public AvatarUpdatedResponse upload(@RequestParam("avatar") MultipartFile file,HttpServletRequest req) throws IOException {
        // Resolve identity before decoding, outside a write transaction. Remembered-token restoration
        // must not roll back if a later image validation fails. The account's @Version guards save.
        UserAccount user=identity.require(req);
        if(file.isEmpty()||file.getSize()>2_097_152L)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto vuota o oltre 2 MB");
        if(file.getContentType()==null||!Set.of("image/jpeg","image/png").contains(file.getContentType()))
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"Carica PNG o JPEG");
        BufferedImage read;
        try(var imageStream=ImageIO.createImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            if(imageStream==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto non riconosciuta");
            var readers=ImageIO.getImageReaders(imageStream);
            if(!readers.hasNext())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto non riconosciuta");
            var reader=readers.next();
            try {
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!((format.equals("png")&&file.getContentType().equals("image/png"))||
                     ((format.equals("jpeg")||format.equals("jpg"))&&file.getContentType().equals("image/jpeg"))))
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Formato della foto non corrispondente");
                reader.setInput(imageStream,true,true);
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(width<16||height<16||width>4000||height>4000)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Immagine non valida (16–4000 px)");
                read=reader.read(0);
            } finally {reader.dispose();}
        } catch(IOException|IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto non valida");}
        if(read==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto non valida");
        double scale=Math.min(1d,Math.min(512d/read.getWidth(),512d/read.getHeight()));
        int w=Math.max(1,(int)(read.getWidth()*scale));int h=Math.max(1,(int)(read.getHeight()*scale));
        BufferedImage clean=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics=clean.createGraphics();
        try {graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
             graphics.drawImage(read,0,0,w,h,null);} finally {graphics.dispose();read.flush();}
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try {if(!ImageIO.write(clean,"png",out))throw new IOException("PNG encoder unavailable");} finally {clean.flush();}
        user.setAvatarData(out.toByteArray());user.setAvatarType("image/png");user.setAvatarUpdatedAt(nextTimestamp(user));
        users.saveAndFlush(user);
        return new AvatarUpdatedResponse(user.getAvatarUpdatedAt().toString());
    }
    /** Remove the current account's avatar and advance its metadata timestamp. */
    @Operation(summary="Remove own avatar",description="CSRF required; advances avatarUpdatedAt even when no image remains.",responses={@ApiResponse(responseCode="204",description="Removed")})
    @DeleteMapping("/profile/avatar") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(HttpServletRequest req){
        UserAccount user=identity.require(req);user.setAvatarData(null);user.setAvatarType(null);
        user.setAvatarUpdatedAt(nextTimestamp(user));users.saveAndFlush(user);
    }
}
