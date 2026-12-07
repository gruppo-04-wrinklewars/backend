package com.wrinklewars.controllers;

import com.wrinklewars.dto.PlayerApiContracts.PublicationResponse;
import com.wrinklewars.entities.StaticPage;
import com.wrinklewars.repositories.StaticPageRepository;
import io.swagger.v3.oas.annotations.Operation;
import java.time.Instant;
import java.util.*;
import org.springframework.web.bind.annotation.*;

/** Exposes FAQs in their original order, followed by currently published announcements. */
@RestController @RequestMapping("/api/public")
public class PublicContentController {
    private static final String DEFAULT_GROUP="Aggiornamenti del Circolo | FAQ | Domande e risposte";
    private final StaticPageRepository pages;
    public PublicContentController(StaticPageRepository pages){this.pages=pages;}

    private static boolean faq(StaticPage page){return page.getSlug().startsWith("faq-");}
    /** Only the 228 canonical seed slugs have an original rank; all staff-created FAQs follow them. */
    private static int originalRank(StaticPage page){
        String slug=page.getSlug();
        if(!slug.matches("faq-original-[1-9][0-9]{0,2}"))return Integer.MAX_VALUE;
        int rank=Integer.parseInt(slug.substring("faq-original-".length()));
        return rank<=228?rank:Integer.MAX_VALUE;
    }

    /** The order is a one-based position in this response, not a persisted field. */
    @Operation(summary="List public FAQ and announcements",description="Original FAQs in numeric seed order, then new FAQs by creation time and ID; visible announcements retain update-time and ID order. group preserves the three-level category. order is the one-based position in the returned array; it may shift when rows are added or withdrawn.")
    @GetMapping("/publications") public List<PublicationResponse> publications(){
        var ordered=pages.publicAt(Instant.now()).stream()
            .sorted(Comparator.comparingInt((StaticPage page)->faq(page)?0:1)
                .thenComparingInt(PublicContentController::originalRank)
                .thenComparing(page->faq(page)?page.getCreatedAt():page.getUpdatedAt())
                .thenComparing(StaticPage::getId)).toList();
        var result=new ArrayList<PublicationResponse>(ordered.size());
        for(int i=0;i<ordered.size();i++){
            var page=ordered.get(i);
            result.add(new PublicationResponse(page.getId(),faq(page)?"faq":"annuncio",page.getTitle(),page.getContent(),
                Objects.toString(page.getMetaDescription(),DEFAULT_GROUP),i+1));
        }
        return result;
    }
}
