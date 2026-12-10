package BITAmin.BE.member.entity;

import BITAmin.BE.member.enums.Role;
import BITAmin.BE.member.enums.Status;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(indexes = {
        @Index(name = "idx_member_status", columnList = "status"),
        @Index(name = "idx_member_email", columnList = "email"),
        @Index(name = "idx_member_username", columnList = "username")
})
@Getter
@Builder
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Member {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long memberId;
    private String name;
    private String gender;
    private String birthDate;
    private String school;
    private String phone;
    private String email;
    private Long cohort;
    @Enumerated(EnumType.STRING)
    private Role role;
    private String username;
    private String password;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(nullable=true)
    private String link1;
    @Column(nullable=true)
    private String link2;
    @Column(nullable=true)
    private String depart;
    private String image;
    public void setStatusPending() {
        this.status = Status.PENDING;
    }
    public void setStatusApprove() {
        this.status = Status.APPROVED;
    }
}
