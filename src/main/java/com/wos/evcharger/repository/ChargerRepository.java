package com.wos.evcharger.repository;

import com.wos.evcharger.entity.Charger;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChargerRepository extends JpaRepository<Charger, Long> {
}
