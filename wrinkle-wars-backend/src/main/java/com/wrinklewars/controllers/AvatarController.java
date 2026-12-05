package com.wrinklewars.controllers;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.time.Instant;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles profile avatar retrieval, validated upload and removal.
 */
@RestController @RequestMapping("/api/profile/avatar")
public class AvatarController {
    private final SessionIdentityService identity;
    private final UserAccountRepository users;
    public AvatarController(SessionIdentityService identity,UserAccountRepository users){this.identity=identity;this.users=users;}
    @GetMapping public ResponseEntity<byte[]> get(HttpServletRequest req) {
        UserAccount u=identity.require(req);
        if(u.getAvatarData()==null)return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(u.getAvatarType())).body(u.getAvatarData());
    }
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public java.util.Map<String,Object> upload(@RequestParam("avatar") MultipartFile file,HttpServletRequest req) throws IOException {
        UserAccount user=identity.require(req);
        if(file.isEmpty()||file.getSize()>2_097_152L)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto vuota o oltre 2 MB");
        if(file.getContentType()==null||!java.util.Set.of("image/jpeg","image/png").contains(file.getContentType()))
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"Carica PNG o JPEG");
        BufferedImage read;
        try(javax.imageio.stream.ImageInputStream imageStream=ImageIO.createImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            java.util.Iterator<javax.imageio.ImageReader> readers=ImageIO.getImageReaders(imageStream);
            if(!readers.hasNext())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto non riconosciuta");
            javax.imageio.ImageReader reader=readers.next();
            try {
                reader.setInput(imageStream,true,true);
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(width<16||height<16||width>4000||height>4000)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Immagine non valida (16–4000 px)");
                read=reader.read(0);
            } finally {reader.dispose();}
        }
        if(read==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Foto non valida");
        double scale=Math.min(1d,Math.min(512d/read.getWidth(),512d/read.getHeight()));
        int w=Math.max(1,(int)(read.getWidth()*scale));int h=Math.max(1,(int)(read.getHeight()*scale));
        BufferedImage clean=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics=clean.createGraphics();
        try {graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
             graphics.drawImage(read,0,0,w,h,null);} finally {graphics.dispose();}
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        ImageIO.write(clean,"png",out);
        user.setAvatarData(out.toByteArray());user.setAvatarType("image/png");user.setAvatarUpdatedAt(Instant.now());
        users.save(user);
        return java.util.Map.of("avatarUpdatedAt",user.getAvatarUpdatedAt().toString());
    }
    @DeleteMapping @ResponseStatus(HttpStatus.NO_CONTENT) @Transactional
    public void delete(HttpServletRequest req){
        UserAccount user=identity.require(req);user.setAvatarData(null);user.setAvatarType(null);
        user.setAvatarUpdatedAt(Instant.now());users.save(user);
    }
}
