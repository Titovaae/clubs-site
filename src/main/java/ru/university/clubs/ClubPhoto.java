package ru.university.clubs;

import jakarta.persistence.*;

/** Фотография кружка. Хранится отдельно от кружка, чтобы списки не загружали картинки. */
@Entity
@Table(name = "club_photos")
public class ClubPhoto {
    /** Совпадает с id кружка. */
    @Id
    private Long clubId;

    /** Готовый JPEG после обработки (см. PhotoProcessor). */
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] data;

    public Long getClubId() { return clubId; }
    public void setClubId(Long clubId) { this.clubId = clubId; }
    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }
}
