
package com.eventProApi.eventpro.service;

import com.eventProApi.eventpro.dto.TicketCheckInResponse;
import com.eventProApi.eventpro.entity.Ticket;
import com.eventProApi.eventpro.entity.enums.StatutBillet;
import com.eventProApi.eventpro.exception.BusinessException;
import com.eventProApi.eventpro.exception.ResourceNotFoundException;
import com.eventProApi.eventpro.repository.TicketRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    private TicketRepository ticketRepository;

    @InjectMocks
    private TicketService ticketService;



    private Ticket createTicket(StatutBillet statut) throws Exception {

        Constructor<Ticket> constructor =
                Ticket.class.getDeclaredConstructor();

        constructor.setAccessible(true);

        Ticket ticket = constructor.newInstance();

        ticket.setId(UUID.randomUUID());
        ticket.setCode(UUID.randomUUID().toString());
        ticket.setStatut(statut);
        ticket.setDateEmission(LocalDate.now());

        return ticket;
    }

    // Successfully ticket

    @Test
    void checkIn_shouldValidateTicketSuccessfully() throws Exception {
        Ticket ticket = createTicket(StatutBillet.VALID);
        String code = ticket.getCode();

        when(ticketRepository.findByCodeForUpdate(code))
                .thenReturn(Optional.of(ticket));

        TicketCheckInResponse response = ticketService.checkIn(code);

        assertNotNull(response);
        assertEquals(ticket.getId(), response.ticketId());
        assertEquals(code, response.code());
        assertEquals(StatutBillet.USED, response.statut());
        assertEquals(LocalDate.now(), response.dateControle());

        assertEquals(StatutBillet.USED, ticket.getStatut());
        assertEquals(LocalDate.now(), ticket.getDateControle());

        verify(ticketRepository).findByCodeForUpdate(code);
    }
    // Ticket not found

    @Test
    void checkIn_shouldThrowExceptionWhenTicketNotFound() {

        String code = UUID.randomUUID().toString();

        when(ticketRepository.findByCodeForUpdate(code))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> ticketService.checkIn(code)
        );

        verify(ticketRepository).findByCodeForUpdate(code);
    }


    // Ticket already used

    @Test
    void checkIn_shouldRejectAlreadyUsedTicket() throws Exception {

        String code = UUID.randomUUID().toString();

        Ticket ticket = createTicket(StatutBillet.USED);

        LocalDate originalControlDate = LocalDate.now().minusDays(1);
        ticket.setDateControle(originalControlDate);

        when(ticketRepository.findByCodeForUpdate(code))
                .thenReturn(Optional.of(ticket));


        assertThrows(
                BusinessException.class,
                () -> ticketService.checkIn(code)
        );

        assertEquals(StatutBillet.USED, ticket.getStatut());
        assertEquals(originalControlDate, ticket.getDateControle());

        verify(ticketRepository).findByCodeForUpdate(code);
    }


    // Canceled tickets

    @Test
    void checkIn_shouldRejectCancelledTicket() throws Exception {

        String code = UUID.randomUUID().toString();

        Ticket ticket = createTicket(StatutBillet.CANCELLED);

        when(ticketRepository.findByCodeForUpdate(code))
                .thenReturn(Optional.of(ticket));

        assertThrows(
                BusinessException.class,
                () -> ticketService.checkIn(code)
        );

        assertEquals(StatutBillet.CANCELLED, ticket.getStatut());

        assertNull(ticket.getDateControle());

        verify(ticketRepository).findByCodeForUpdate(code);
    }
}
