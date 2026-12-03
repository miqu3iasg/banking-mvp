package com.miqu3iasg.banking.boleto.repository;

import com.miqu3iasg.banking.boleto.domain.Boleto;
import com.miqu3iasg.banking.boleto.domain.BoletoStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for {@link Boleto} entities. */
@Repository
public interface BoletoRepository extends JpaRepository<Boleto, UUID> {

    /**
     * Finds a boleto by provider charge ID.
     *
     * @param providerChargeId the provider charge ID
     * @return the matching boleto, or empty
     */
    Optional<Boleto> findByProviderChargeId(long providerChargeId);

    /**
     * Finds all boletos by status and due date before the given date.
     *
     * @param status the boleto status
     * @param date the date threshold
     * @return a list of boletos
     */
    List<Boleto> findAllByStatusAndDueDateBefore(BoletoStatus status, LocalDate date);

    /**
     * Efficient expiration query using partial index on (due_date) WHERE status = 'PENDING'.
     * Equivalent to {@link #findAllByStatusAndDueDateBefore} but relies on the filtered index
     * defined in the Flyway migration for performance at scale.
     *
     * @param today the date threshold
     * @return a list of pending overdue boletos
     */
    @Query("SELECT b FROM Boleto b WHERE b.status = 'PENDING' AND b.dueDate < :today")
    List<Boleto> findAllPendingOverdue(LocalDate today);

    /**
     * Paginated query for pending overdue boletos to avoid memory issues.
     *
     * @param today the date threshold
     * @param pageable the pagination and sorting specification
     * @return a page of pending overdue boletos
     */
    @Query("SELECT b FROM Boleto b WHERE b.status = 'PENDING' AND b.dueDate < :today")
    Page<Boleto> findAllPendingOverdue(LocalDate today, Pageable pageable);
}
