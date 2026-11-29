package vn.sakuralearn.dao;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.PaymentTransaction;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    @Query("SELECT p FROM PaymentTransaction p WHERE p.provider = :provider AND p.providerTxnId = :providerTxnId")
    Optional<PaymentTransaction> findByProviderAndProviderTxnId(@Param("provider") String provider, @Param("providerTxnId") String providerTxnId);
}
