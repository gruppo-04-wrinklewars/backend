package com.wrinklewars.dto;

import com.wrinklewars.entities.GameMode;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.ArraySchema;

/**
 * Request payload for creating or updating a deck.
 */
public record DeckRequest(@Schema(maxLength=100,description="Required when saving; ignored by composition validation") String name,
    @ArraySchema(arraySchema=@Schema(description="Global model IDs, repeated per copy; order is not significant"),schema=@Schema(type="integer",format="int64")) List<Long> cardIds,
    @Schema(defaultValue="BASE",description="Omitted or null means BASE; AILMENTS returns 409") GameMode mode) {
    /** Reject fractional or overflowing IDs rather than coercing them to different card models. */
    @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
    public static DeckRequest read(@JsonProperty("name") String name,@JsonProperty("cardIds") List<Object> cardIds,@JsonProperty("mode") GameMode mode) {
        return new DeckRequest(name,cardIds==null?null:cardIds.stream().map(x->x==null?null:Long.valueOf(x.toString())).toList(),mode);
    }
    public DeckRequest(String name, List<Long> cardIds) {
        this(name, cardIds, GameMode.BASE);
    }
}
