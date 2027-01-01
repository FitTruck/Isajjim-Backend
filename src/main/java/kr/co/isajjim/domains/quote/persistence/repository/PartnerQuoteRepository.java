package kr.co.isajjim.domains.quote.persistence.repository;

import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface PartnerQuoteRepository extends JpaRepository<PartnerQuote, Long> {

    record PartnerAmount(Long partnerId, Long amount) {}

    record BookedDay(Long partnerId, LocalDate movingDate) {}

    List<PartnerQuote> findByQuoteRequest_IdOrderById(Long quoteRequestId);

    List<PartnerQuote> findByQuoteRequest_IdInOrderById(Collection<Long> quoteRequestIds);

    @EntityGraph(attributePaths = "quoteRequest")
    Optional<PartnerQuote> findByQuoteRequest_IdAndPartnerId(Long quoteRequestId, Long partnerId);

    @Query("""
            select q from PartnerQuote q join fetch q.quoteRequest r
            where q.price is not null
            and ((q.partnerId = :userId and r.customerId in :otherIds)
                or (r.customerId = :userId and q.partnerId in :otherIds))
            """)
    List<PartnerQuote> findSentBetween(@Param("userId") Long userId, @Param("otherIds") Collection<Long> otherIds);

    @Query("select q.partnerId from PartnerQuote q where q.id = :id and q.quoteRequest.id = :quoteRequestId")
    Optional<Long> findPartnerId(@Param("id") Long id, @Param("quoteRequestId") Long quoteRequestId);

    @Query("select q.quoteRequest.id from PartnerQuote q where q.partnerId = :partnerId and q.status = :status order by q.id")
    List<Long> findRequestIdsByPartnerIdAndStatus(@Param("partnerId") Long partnerId,
                                                  @Param("status") PartnerQuoteStatus status);

    boolean existsByPartnerIdAndQuoteRequest_CustomerIdAndStatus(Long partnerId, Long customerId,
                                                                 PartnerQuoteStatus status);

    boolean existsByPartnerIdAndStatus(Long partnerId, PartnerQuoteStatus status);

    @Query(value = """
            select q from PartnerQuote q join fetch q.quoteRequest
            where q.partnerId = :partnerId and (:status is null or q.status = :status) order by q.id desc
            """, countQuery = """
            select count(q) from PartnerQuote q
            where q.partnerId = :partnerId and (:status is null or q.status = :status)
            """)
    Page<PartnerQuote> findByPartner(@Param("partnerId") Long partnerId, @Param("status") PartnerQuoteStatus status,
                                     Pageable pageable);

    @Query("""
            select q from PartnerQuote q join fetch q.quoteRequest r
            where q.partnerId = :partnerId and q.status = :status and r.movingDate between :from and :to
            order by r.movingDate, q.id
            """)
    List<PartnerQuote> findSchedule(@Param("partnerId") Long partnerId, @Param("status") PartnerQuoteStatus status,
                                    @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select q from PartnerQuote q join fetch q.quoteRequest r
            where q.partnerId = :partnerId and r.movingDate >= :today
            and q.status = kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus.SENT
            and r.status = kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus.OPEN
            order by q.id
            """)
    List<PartnerQuote> findOpenSent(@Param("partnerId") Long partnerId, @Param("today") LocalDate today);

    // 이사를 당일에 마쳐도 그날은 한 건을 맡은 날이므로 완료한 이사도 센다.
    @Query("""
            select q.partnerId, r.movingDate from PartnerQuote q join q.quoteRequest r
            where q.partnerId in :partnerIds and r.movingDate in :movingDates
            and q.status in (kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus.SELECTED,
                kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus.COMPLETED)
            """)
    Set<BookedDay> findBookedDays(@Param("partnerIds") Collection<Long> partnerIds,
                                  @Param("movingDates") Collection<LocalDate> movingDates);

    @Query("""
            select q.partnerId, count(q) from PartnerQuote q
            where q.partnerId in :partnerIds and q.createdDate >= :since group by q.partnerId
            """)
    List<PartnerAmount> countReceivedSince(@Param("partnerIds") Collection<Long> partnerIds,
                                           @Param("since") LocalDateTime since);

    @Modifying(flushAutomatically = true)
    @Query("update PartnerQuote q set q.status = :closed where q.partnerId = :partnerId and q.status in :statuses")
    void closeByPartner(@Param("partnerId") Long partnerId, @Param("statuses") Collection<PartnerQuoteStatus> statuses,
                        @Param("closed") PartnerQuoteStatus closed);
}
