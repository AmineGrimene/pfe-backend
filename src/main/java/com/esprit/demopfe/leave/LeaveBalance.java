package com.esprit.demopfe.leave;

import com.esprit.demopfe.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(schema = "public", name = "leave_balances")
public class LeaveBalance {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private int year;

    @Column(nullable = false, precision = 10, scale = 1)
    private BigDecimal allocatedDays;

    protected LeaveBalance() {}

    LeaveBalance(User user, int year) {
        this.user = user;
        this.year = year;
    }

    BigDecimal getAllocatedDays() {
        return allocatedDays;
    }

    void allocate(BigDecimal days) {
        allocatedDays = days;
    }
}
