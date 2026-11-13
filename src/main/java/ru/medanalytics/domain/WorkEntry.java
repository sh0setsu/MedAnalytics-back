package ru.medanalytics.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "work_entry")
@Getter
@Setter
@NoArgsConstructor
public class WorkEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long shiftId;

    @Column(nullable = false)
    private Long catalogItemId;

    @Column(nullable = false, length = 40)
    private String serviceCode;

    @Column(nullable = false, length = 200)
    private String serviceName;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitValue;

    @Version
    private long version;

    public BigDecimal totalUnits() {
        return unitValue.multiply(BigDecimal.valueOf(quantity));
    }
}