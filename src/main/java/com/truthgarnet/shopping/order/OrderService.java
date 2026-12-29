package com.truthgarnet.shopping.order;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.truthgarnet.shopping.common.CustomException;
import com.truthgarnet.shopping.common.ErrorCode;
import com.truthgarnet.shopping.common.FieldErrorResponse;
import com.truthgarnet.shopping.order.OrderEntity.OrderStatus;
import com.truthgarnet.shopping.orderItem.OrderItemEntity;
import com.truthgarnet.shopping.orderItem.OrderItemRepository;
import com.truthgarnet.shopping.orderItem.OrderItemRequest;
import com.truthgarnet.shopping.orderItem.OrderItemResponse;
import com.truthgarnet.shopping.product.ProductEntity;
import com.truthgarnet.shopping.product.ProductRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final OrderItemRepository orderItemRepository;

    @Transactional
    public OrderResponse insertOrders(OrderRequest orderRequest) {
        // 0. product 조회
        List<OrderItemRequest> items = orderRequest.getItems();
        List<Long> productSeqs = items.stream().map(item -> (item.getProductSeq())).collect(Collectors.toList());

        List<ProductEntity> products = productRepository.findByProductSeqInOrderByProductSeqAsc(productSeqs);

        // 0-1. 상품이 없는 경우 로그 처리
        Set<Long> existsSeqs = products.stream().map(ProductEntity::getProductSeq).collect(Collectors.toSet());

        // 0-1-1. 존재하지 않는 상품 에러 처리
        List<FieldErrorResponse> notFoundErrors = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Long seq = items.get(i).getProductSeq();

            if (!existsSeqs.contains(seq)) {
                notFoundErrors.add(new FieldErrorResponse("items[" + i + "].productSeq",
                        ErrorCode.PRODUCT_NOT_FOUND.getMessage()));
            }
        }

        if (!notFoundErrors.isEmpty()) {
            log.warn("상품이 존재하지 않는 Seqs: {}", notFoundErrors);
            throw new CustomException(ErrorCode.PRODUCT_NOT_FOUND, notFoundErrors);
        }

        Map<Long, ProductEntity> productMap = products.stream()
                .collect(Collectors.toMap(
                        ProductEntity::getProductSeq, product -> product));

        Map<Long, Integer> remainingStockMap = products.stream()
                .collect(Collectors.toMap(ProductEntity::getProductSeq, ProductEntity::getStock));

        // 0-2. product 재고 검증
        List<FieldErrorResponse> outOfErrors = new ArrayList<>();
        for (int i = 0; i < orderRequest.getItems().size(); i++) {
            OrderItemRequest orderItem = orderRequest.getItems().get(i);
            Integer stock = remainingStockMap.get(orderItem.getProductSeq());

            if (stock - orderItem.getQuantity() < 0) {
                outOfErrors.add(new FieldErrorResponse("items[" + i + "].productSeq",
                        ErrorCode.OUT_OF_STOCK.getMessage()));
            } else {
                stock -= orderItem.getQuantity();
                remainingStockMap.put(orderItem.getProductSeq(), stock);
            }
        }

        if (!outOfErrors.isEmpty()) {
            throw new CustomException(ErrorCode.OUT_OF_STOCK, outOfErrors);
        }

        for (OrderItemRequest orderItem : orderRequest.getItems()) {
            ProductEntity product = productMap.get(orderItem.getProductSeq());
            int stock = product.getStock();

            stock -= orderItem.getQuantity();
            product.setStock(stock);

            productRepository.save(product);
        }

        // 1. order 생성
        OrderEntity orderEntity = new OrderEntity();

        orderEntity.setStatus(OrderStatus.PENDING);

        LocalDateTime now = LocalDateTime.now();
        orderEntity.setCreatedAt(now);

        OrderEntity saveOrder = orderRepository.save(orderEntity);

        // 2. orderItem 생성
        List<OrderItemEntity> orderItems = new ArrayList<OrderItemEntity>();
        for (OrderItemRequest item : orderRequest.getItems()) {
            ProductEntity product = productMap.get(item.getProductSeq());
            OrderItemEntity orderItem = new OrderItemEntity();

            orderItem.setProductSeq(item.getProductSeq());
            orderItem.setProductName(product.getProductName());
            orderItem.setQuantity(item.getQuantity());
            orderItem.setUnitPrice(product.getPrice());
            orderItem.setOrderSeq(saveOrder.getOrderSeq());
            orderItems.add(orderItem);
        }
        List<OrderItemEntity> orderItemEntity = orderItemRepository.saveAll(orderItems);

        List<OrderItemResponse> orderItemResponses = orderItemEntity.stream()
                .map(entity -> new OrderItemResponse(entity.getOrderItemSeq(), entity.getProductSeq(),
                        entity.getQuantity(), entity.getUnitPrice()))
                .collect(Collectors.toList());

        return new OrderResponse(saveOrder.getOrderSeq(), orderItemResponses, saveOrder.getStatus());
    }

    @Transactional
     public OrderResponse insertOrdersWithConditionalUpdate(OrderRequest orderRequest) {
        // 0-0. 상품 seq 순서 오름차순 (데드락 방지)
        List<OrderItemRequest> items = orderRequest.getItems();

        List<Long> productSeqs = items.stream().map(item -> (item.getProductSeq())).collect(Collectors.toList());
        List<Integer> sortedIndexes = IntStream.range(0, items.size())  
            .boxed()
            .sorted(Comparator.comparing(i -> items.get(i).getProductSeq()))   // [1, 0]
            .toList();

        // 0-1. product 재고 차감
        List<FieldErrorResponse> outOfErrors = new ArrayList<>();
        for (int i : sortedIndexes) {
            OrderItemRequest orderItem = items.get(i);
            
            int success = productRepository.decreaseStock(orderItem.getProductSeq(), orderItem.getQuantity());
            if (success == 0) {
                outOfErrors.add(new FieldErrorResponse("items[" + i + "].productSeq",
                    ErrorCode.OUT_OF_STOCK.getMessage()));
            }
        }

        List<ProductEntity> products = productRepository.findAllById(productSeqs);

        // 0-2. 상품이 없는 경우 로그 처리
        Set<Long> existsSeqs = products.stream().map(ProductEntity::getProductSeq).collect(Collectors.toSet());

        // 0-3. 존재하지 않는 상품 에러 처리
        List<FieldErrorResponse> notFoundErrors = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Long seq = items.get(i).getProductSeq();

            if (!existsSeqs.contains(seq)) {
                notFoundErrors.add(new FieldErrorResponse("items[" + i + "].productSeq",
                        ErrorCode.PRODUCT_NOT_FOUND.getMessage()));
            }
        }

        if (!notFoundErrors.isEmpty()) {
            log.warn("상품이 존재하지 않는 Seqs: {}", notFoundErrors);
            throw new CustomException(ErrorCode.PRODUCT_NOT_FOUND, notFoundErrors);
        }

        if (!outOfErrors.isEmpty()) {
            throw new CustomException(ErrorCode.OUT_OF_STOCK, outOfErrors);
        }

        Map<Long, ProductEntity> productMap = products.stream()
                .collect(Collectors.toMap(
                        ProductEntity::getProductSeq, product -> product));
   
        // 1. order 생성
        OrderEntity orderEntity = new OrderEntity();

        orderEntity.setStatus(OrderStatus.PENDING);

        LocalDateTime now = LocalDateTime.now();
        orderEntity.setCreatedAt(now);

        OrderEntity saveOrder = orderRepository.save(orderEntity);

        // 2. orderItem 생성
        List<OrderItemEntity> orderItems = new ArrayList<OrderItemEntity>();
        for (OrderItemRequest item : orderRequest.getItems()) {
            ProductEntity product = productMap.get(item.getProductSeq());
            OrderItemEntity orderItem = new OrderItemEntity();

            orderItem.setProductSeq(item.getProductSeq());
            orderItem.setProductName(product.getProductName());
            orderItem.setQuantity(item.getQuantity());
            orderItem.setUnitPrice(product.getPrice());
            orderItem.setOrderSeq(saveOrder.getOrderSeq());
            orderItems.add(orderItem);
        }
        List<OrderItemEntity> orderItemEntity = orderItemRepository.saveAll(orderItems);

        List<OrderItemResponse> orderItemResponses = orderItemEntity.stream()
                .map(entity -> new OrderItemResponse(entity.getOrderItemSeq(), entity.getProductSeq(),
                        entity.getQuantity(), entity.getUnitPrice()))
                .collect(Collectors.toList());

        return new OrderResponse(saveOrder.getOrderSeq(), orderItemResponses, saveOrder.getStatus());
    }
}
