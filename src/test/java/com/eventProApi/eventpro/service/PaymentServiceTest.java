
package com.eventProApi.eventpro.service;

import com.eventProApi.eventpro.dto.*;
import com.eventProApi.eventpro.entity.*;
import com.eventProApi.eventpro.entity.enums.*;
import com.eventProApi.eventpro.exception.*;
import com.eventProApi.eventpro.mapper.PaymentMapper;
import com.eventProApi.eventpro.repository.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private PaymentMapper paymentMapper;

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private TicketCategoriesPerEventRepository ticketCategoriesPerEventRepository;

    @InjectMocks
    private PaymentService paymentService;



    private Reservation createReservation() {

        Reservation reservation = new Reservation();

        reservation.setId(UUID.randomUUID());
        reservation.setReference(UUID.randomUUID().toString());
        reservation.setStatut(StatutReservation.PENDING);
        reservation.setMontantTotal(new BigDecimal("600.00"));
        reservation.setDateCreation(LocalDateTime.now());
        reservation.setDateExpiration(LocalDateTime.now().plusMinutes(10));

        return reservation;
    }

    private Payment createPayment(Reservation reservation) {

        Payment payment = new Payment();

        payment.setId(UUID.randomUUID());
        payment.setReference(UUID.randomUUID().toString());
        payment.setMontant(reservation.getMontantTotal());
        payment.setDateCreation(LocalDateTime.now());
        payment.setStatut(PaymentStatus.PENDING);
        payment.setReservation(reservation);

        return payment;
    }

    private TicketCategoriesPerEvent createAssignment(
            int reservedQuantity,
            int soldQuantity,
            int totalQuantity) {

        TicketCategory category = new TicketCategory();
        category.setId(UUID.randomUUID());
        category.setName("PREMIUM");

        TicketCategoriesPerEvent assignment =
                new TicketCategoriesPerEvent();

        assignment.setId(UUID.randomUUID());
        assignment.setCategory(category);
        assignment.setUnitPrice(new BigDecimal("300.00"));
        assignment.setTotalQuantity(totalQuantity);
        assignment.setReservedQuantity(reservedQuantity);
        assignment.setSoldQuantity(soldQuantity);
        assignment.setMaxQuotaPerClient(5);

        return assignment;
    }

    private ReservationLine createReservationLine(
            Reservation reservation,
            TicketCategoriesPerEvent assignment,
            long quantity) {

        ReservationLine line = new ReservationLine();

        line.setId(UUID.randomUUID());
        line.setReservation(reservation);
        line.setTicketCategoryForEvent(assignment);
        line.setQuantite(quantity);
        line.setPrixUnitaire(new BigDecimal("300.00"));
        line.setSousTotal(
                new BigDecimal("300.00").multiply(BigDecimal.valueOf(quantity))
        );

        reservation.getReservationLines().add(line);

        return line;
    }

    private PaymentResponse createResponse(Payment payment) {

        return new PaymentResponse(
                payment.getId(),
                payment.getReference(),
                payment.getMontant(),
                payment.getStatut(),
                payment.getDateCreation(),
                payment.getDatePaiement(),
                payment.getReservation().getId()
        );
    }

    private void mockPaymentResponse() {

        when(paymentMapper.toResponse(any(Payment.class)))
                .thenAnswer(invocation ->
                        createResponse(invocation.getArgument(0))
                );
    }

    private void mockPaymentSave() {
        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> {
                    Payment payment = invocation.getArgument(0);

                    if (payment.getId() == null) {
                        payment.setId(UUID.randomUUID());
                    }

                    return payment;
                });
    }

    private void verifyPaymentNotSaved() {

        verify(paymentRepository, never())
                .save(any(Payment.class));

    }


   // Create payment test

    @Test
    void createPayment_shouldCreatePaymentSuccessfully() {

        UUID reservationId = UUID.randomUUID();

        Reservation reservation = createReservation();
        reservation.setId(reservationId);

        CreatePaymentRequest request =
                new CreatePaymentRequest(reservationId);

        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        mockPaymentSave();
        mockPaymentResponse();

        PaymentResponse response =
                paymentService.createPayment(request);

        assertNotNull(response);
        assertNotNull(response.id());
        assertNotNull(response.reference());

        assertEquals(
                PaymentStatus.PENDING,
                response.statut()
        );

        assertEquals(
                new BigDecimal("600.00"),
                response.montant()
        );

        assertEquals(reservationId, response.reservationId());

        assertEquals(1, reservation.getPayments().size());

        Payment payment = reservation.getPayments().get(0);

        assertSame(reservation, payment.getReservation());
        assertEquals(PaymentStatus.PENDING, payment.getStatut());

        verify(reservationRepository).findByIdForUpdate(reservationId);
        verify(paymentRepository).save(payment);
        verify(paymentMapper).toResponse(payment);
    }


    @Test
    void createPayment_shouldThrowExceptionWhenReservationNotFound() {

        UUID reservationId = UUID.randomUUID();

        CreatePaymentRequest request =
                new CreatePaymentRequest(reservationId);

        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> paymentService.createPayment(request)
        );

        verifyPaymentNotSaved();
        verifyNoInteractions(paymentMapper);
    }


    @Test
    void createPayment_shouldRejectNonPendingReservation() {

        UUID reservationId = UUID.randomUUID();

        Reservation reservation = createReservation();
        reservation.setStatut(StatutReservation.CONFIRMED);

        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        CreatePaymentRequest request =
                new CreatePaymentRequest(reservationId);

        assertThrows(
                BusinessException.class,
                () -> paymentService.createPayment(request)
        );

        verifyPaymentNotSaved();
        verifyNoInteractions(paymentMapper);
    }


    @Test
    void createPayment_shouldRejectExpiredReservation() {

        UUID reservationId = UUID.randomUUID();

        Reservation reservation = createReservation();
        reservation.setDateExpiration(LocalDateTime.now().minusMinutes(1));

        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        CreatePaymentRequest request =
                new CreatePaymentRequest(reservationId);

        assertThrows(
                BusinessException.class,
                () -> paymentService.createPayment(request)
        );

        verifyPaymentNotSaved();
        verifyNoInteractions(paymentMapper);
    }


    @Test
    void createPayment_shouldRejectExistingPendingPayment() {

        UUID reservationId = UUID.randomUUID();

        Reservation reservation = createReservation();

        Payment existingPayment = createPayment(reservation);

        reservation.getPayments().add(existingPayment);

        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        CreatePaymentRequest request =
                new CreatePaymentRequest(reservationId);

        assertThrows(
                BusinessException.class,
                () -> paymentService.createPayment(request)
        );

        verifyPaymentNotSaved();
        verifyNoInteractions(paymentMapper);
    }


    @Test
    void createPayment_shouldRejectExistingSuccessfulPayment() {

        UUID reservationId = UUID.randomUUID();

        Reservation reservation = createReservation();

        Payment existingPayment = createPayment(reservation);
        existingPayment.setStatut(PaymentStatus.SUCCESS);

        reservation.getPayments().add(existingPayment);

        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        CreatePaymentRequest request =
                new CreatePaymentRequest(reservationId);

        assertThrows(
                BusinessException.class,
                () -> paymentService.createPayment(request)
        );

        verifyPaymentNotSaved();
        verifyNoInteractions(paymentMapper);
    }


   // Validation test

    @Test
    void processPayment_shouldRejectNullResult() {

        UUID paymentId = UUID.randomUUID();

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(paymentId, null)
        );

        verifyNoInteractions(paymentRepository);
        verifyNoInteractions(reservationRepository);
    }


    @Test
    void processPayment_shouldRejectPendingResult() {

        UUID paymentId = UUID.randomUUID();

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.PENDING
                )
        );

        verifyNoInteractions(paymentRepository);
        verifyNoInteractions(reservationRepository);
    }


    @Test
    void processPayment_shouldThrowExceptionWhenPaymentNotFound() {

        UUID paymentId = UUID.randomUUID();

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        verifyNoInteractions(reservationRepository);
    }


    @Test
    void processPayment_shouldRejectAlreadyProcessedPayment() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();

        Payment payment = createPayment(reservation);
        payment.setStatut(PaymentStatus.SUCCESS);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        verifyNoInteractions(reservationRepository);
        verifyPaymentNotSaved();
    }


    @Test
    void processPayment_shouldThrowExceptionWhenReservationNotFound() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();

        Payment payment = createPayment(reservation);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        verifyPaymentNotSaved();
    }


    @Test
    void processPayment_shouldRejectNonPendingReservation() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();
        reservation.setStatut(StatutReservation.CONFIRMED);

        Payment payment = createPayment(reservation);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        verifyNoInteractions(ticketCategoriesPerEventRepository);
        verifyNoInteractions(ticketRepository);
        verifyPaymentNotSaved();
    }


    @Test
    void processPayment_shouldRejectExpiredReservation() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();
        reservation.setDateExpiration(LocalDateTime.now().minusMinutes(1));

        Payment payment = createPayment(reservation);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        verifyNoInteractions(ticketCategoriesPerEventRepository);
        verifyNoInteractions(ticketRepository);
        verifyPaymentNotSaved();
    }


   // Failed payment

    @Test
    void processPayment_shouldMarkPaymentAsFailed() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();
        Payment payment = createPayment(reservation);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        mockPaymentSave();
        mockPaymentResponse();

        PaymentResponse response =
                paymentService.processPayment(
                        paymentId,
                        PaymentStatus.FAILED
                );

        assertNotNull(response);

        assertEquals(PaymentStatus.FAILED, payment.getStatut());

        assertEquals(
                StatutReservation.PENDING,
                reservation.getStatut()
        );

        assertNull(payment.getDatePaiement());

        verify(paymentRepository).save(payment);
        verify(paymentMapper).toResponse(payment);

        verifyNoInteractions(ticketRepository);
        verifyNoInteractions(ticketCategoriesPerEventRepository);
    }


   // Successfully payment creation

    @Test
    void processPayment_shouldConfirmReservationAndGenerateTickets() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();

        Payment payment = createPayment(reservation);

        TicketCategoriesPerEvent assignment =
                createAssignment(2, 0, 10);

        createReservationLine(reservation, assignment, 2);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        when(ticketCategoriesPerEventRepository.findByIdForUpdate(
                assignment.getId()
        )).thenReturn(Optional.of(assignment));

        mockPaymentSave();
        mockPaymentResponse();

        PaymentResponse response =
                paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                );

        assertNotNull(response);

        assertEquals(PaymentStatus.SUCCESS, payment.getStatut());

        assertEquals(
                StatutReservation.CONFIRMED,
                reservation.getStatut()
        );

        assertNotNull(payment.getDatePaiement());

        assertEquals(0, assignment.getReservedQuantity());
        assertEquals(2, assignment.getSoldQuantity());

        verify(ticketRepository).saveAll(anyList());

        verify(ticketCategoriesPerEventRepository)
                .findByIdForUpdate(assignment.getId());

        verify(paymentRepository).save(payment);
        verify(paymentMapper).toResponse(payment);
    }


    @Test
    void processPayment_shouldThrowExceptionWhenAssignmentNotFound() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();
        Payment payment = createPayment(reservation);

        TicketCategoriesPerEvent assignment =
                createAssignment(2, 0, 10);

        createReservationLine(reservation, assignment, 2);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        when(ticketCategoriesPerEventRepository.findByIdForUpdate(
                assignment.getId()
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        verify(ticketRepository, never()).saveAll(anyList());
        verifyPaymentNotSaved();
    }


    @Test
    void processPayment_shouldRejectInsufficientReservedQuantity() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();
        Payment payment = createPayment(reservation);

        TicketCategoriesPerEvent assignment =
                createAssignment(1, 0, 10);

        createReservationLine(reservation, assignment, 2);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        when(ticketCategoriesPerEventRepository.findByIdForUpdate(
                assignment.getId()
        )).thenReturn(Optional.of(assignment));

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        assertEquals(1, assignment.getReservedQuantity());
        assertEquals(0, assignment.getSoldQuantity());

        verify(ticketRepository, never()).saveAll(anyList());
        verifyPaymentNotSaved();
    }


    @Test
    void processPayment_shouldRejectTicketCapacityExceeded() {

        UUID paymentId = UUID.randomUUID();

        Reservation reservation = createReservation();
        Payment payment = createPayment(reservation);

        TicketCategoriesPerEvent assignment =
                createAssignment(2, 9, 10);

        createReservationLine(reservation, assignment, 2);

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(reservationRepository.findByIdForUpdate(reservation.getId()))
                .thenReturn(Optional.of(reservation));

        when(ticketCategoriesPerEventRepository.findByIdForUpdate(
                assignment.getId()
        )).thenReturn(Optional.of(assignment));

        assertThrows(
                BusinessException.class,
                () -> paymentService.processPayment(
                        paymentId,
                        PaymentStatus.SUCCESS
                )
        );

        assertEquals(2, assignment.getReservedQuantity());
        assertEquals(9, assignment.getSoldQuantity());

        verify(ticketRepository, never()).saveAll(anyList());
        verifyPaymentNotSaved();
    }
}
