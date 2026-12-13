package com.dvmotos.client;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ClientRepository extends JpaRepository<Client, Long> {
    boolean existsByDocumentNumber(String documentNumber);

    @Query("SELECT c FROM Client c WHERE (:active IS NULL OR c.active = :active) AND (LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%')) OR c.documentNumber LIKE CONCAT('%', :search, '%') OR c.phone LIKE CONCAT('%', :search, '%'))")
    Page<Client> search(@Param("search") String search, @Param("active") Boolean active, Pageable pageable);

    @Query("SELECT COUNT(1) FROM Client c WHERE c.active = true")
    Long countActiveClients();
}
