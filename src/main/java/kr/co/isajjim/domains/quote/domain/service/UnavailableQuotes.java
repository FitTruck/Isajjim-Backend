package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository.BookedDay;

import java.util.Set;

// 고객이 아직 업체를 고르지 않은 견적 중 업체가 맡을 수 없는 것. 그날 예약이 있는지, 쉬는지, 트럭이 모자라는지를 구분한다.
public record UnavailableQuotes(Set<BookedDay> booked, Set<BookedDay> closed, Set<Long> shortOfTrucks) {

    public static final UnavailableQuotes NONE = new UnavailableQuotes(Set.of(), Set.of(), Set.of());

    public boolean isBooked(PartnerQuote quote) {
        return quote.isUndecided() && booked.contains(day(quote));
    }

    public boolean isClosed(PartnerQuote quote) {
        return quote.isUndecided() && closed.contains(day(quote));
    }

    public boolean isShortOfTrucks(PartnerQuote quote) {
        return quote.isUndecided() && shortOfTrucks.contains(quote.getId());
    }

    public boolean contains(PartnerQuote quote) {
        return isBooked(quote) || isClosed(quote) || isShortOfTrucks(quote);
    }

    private static BookedDay day(PartnerQuote quote) {
        return new BookedDay(quote.getPartnerId(), quote.getQuoteRequest().getMovingDate());
    }
}
