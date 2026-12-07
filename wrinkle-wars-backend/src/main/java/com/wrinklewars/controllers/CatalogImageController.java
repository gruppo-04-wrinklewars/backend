package com.wrinklewars.controllers;

import com.wrinklewars.services.CatalogImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.WebRequest;

/** Public raster image endpoints for catalog models, including retired ones. */
@RestController
@RequestMapping("/api/images")
public class CatalogImageController {
    private final CatalogImageService images;
    public CatalogImageController(CatalogImageService images){this.images=images;}
    @Operation(summary="Read a card model image",responses={@ApiResponse(responseCode="200",description="Validated raster image",content={@Content(mediaType="image/png",schema=@Schema(type="string",format="binary")),@Content(mediaType="image/jpeg",schema=@Schema(type="string",format="binary")),@Content(mediaType="image/webp",schema=@Schema(type="string",format="binary"))}),@ApiResponse(responseCode="304",description="Unchanged"),@ApiResponse(responseCode="404",description="Image not found")})
    @GetMapping("/cards/{id}") public ResponseEntity<byte[]> card(@PathVariable int id,WebRequest request){return response(images.readCard(id),request);}
    @Operation(summary="Read a pack model image",responses={@ApiResponse(responseCode="200",description="Validated raster image",content={@Content(mediaType="image/png",schema=@Schema(type="string",format="binary")),@Content(mediaType="image/jpeg",schema=@Schema(type="string",format="binary")),@Content(mediaType="image/webp",schema=@Schema(type="string",format="binary"))}),@ApiResponse(responseCode="304",description="Unchanged"),@ApiResponse(responseCode="404",description="Image not found")})
    @GetMapping("/packs/{id}") public ResponseEntity<byte[]> pack(@PathVariable int id,WebRequest request){return response(images.readPack(id),request);}
    private ResponseEntity<byte[]> response(CatalogImageService.Payload image,WebRequest request){
        // URLs stay stable after replacement. Public caches may keep bytes but must revalidate before reuse.
        var cache=CacheControl.noCache().cachePublic();String etag=image.etag();
        if(request.checkNotModified(etag))return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(cache).build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.type())).eTag(etag).cacheControl(cache)
            .header("X-Content-Type-Options","nosniff").body(image.bytes());
    }
}
