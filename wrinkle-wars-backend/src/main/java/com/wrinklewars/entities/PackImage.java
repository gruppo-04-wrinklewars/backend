package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;

/** One optional, separately stored image per model. The parent never loads this entity implicitly. */
@Entity
@Table(name="pack_images")
@org.hibernate.annotations.Check(constraints="image_type in ('image/png','image/jpeg','image/webp') and octet_length(image_data) between 1 and 10485760")
public class PackImage {
    @Id @Column(name="pack_id",nullable=false)
    private Integer packId;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARBINARY)
    @Column(name="image_data",nullable=false,columnDefinition="bytea")
    private byte[] imageData;
    @Column(name="image_type",nullable=false,length=30)
    private String imageType;
    @Column(name="updated_at",nullable=false)
    private Instant updatedAt;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="pack_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_pack_images_pack_id"))
    @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE)
    private CardPack model;
    protected PackImage() {}
    public PackImage(Integer id,byte[] data,String type) {this.packId=id;replace(data,type);}
    public void replace(byte[] data,String type) {imageData=data;imageType=type;updatedAt=Instant.now();}
    public Integer getPackId() {return packId;}
    public byte[] getImageData() {return imageData;}
    public String getImageType() {return imageType;}
    public Instant getUpdatedAt() {return updatedAt;}
}
