package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;

/** One optional, separately stored image per model. The parent never loads this entity implicitly. */
@Entity
@Table(name="card_images")
@org.hibernate.annotations.Check(constraints="image_type in ('image/png','image/jpeg','image/webp') and octet_length(image_data) between 1 and 10485760")
public class CardImage {
    @Id @Column(name="card_id",nullable=false)
    private Integer cardId;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARBINARY)
    @Column(name="image_data",nullable=false,columnDefinition="bytea")
    private byte[] imageData;
    @Column(name="image_type",nullable=false,length=30)
    private String imageType;
    @Column(name="updated_at",nullable=false)
    private Instant updatedAt;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="card_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_card_images_card_id"))
    @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE)
    private CardCatalog model;
    protected CardImage() {}
    public CardImage(Integer id,byte[] data,String type) {this.cardId=id;replace(data,type);}
    public void replace(byte[] data,String type) {imageData=data;imageType=type;updatedAt=Instant.now();}
    public Integer getCardId() {return cardId;}
    public byte[] getImageData() {return imageData;}
    public String getImageType() {return imageType;}
    public Instant getUpdatedAt() {return updatedAt;}
}
