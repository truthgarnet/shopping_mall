package com.truthgarnet.shopping.order;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;

import com.truthgarnet.shopping.common.CustomException;
import com.truthgarnet.shopping.common.ErrorCode;
import com.truthgarnet.shopping.common.FieldErrorResponse;
import com.truthgarnet.shopping.orderItem.OrderItemRepository;
import com.truthgarnet.shopping.orderItem.OrderItemRequest;
import com.truthgarnet.shopping.product.ProductEntity;
import com.truthgarnet.shopping.product.ProductRepository;

@SpringBootTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
public class OrderServiceTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    private List<Long> saveProductsSeq = new ArrayList<>();

    @BeforeEach
    void init() {
        // given A, B의 개수 각각 10개
        productRepository.deleteAll();
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();

        ProductEntity productA = new ProductEntity();
        productA.setProductName("상품A");
        productA.setPrice(1000);
        productA.setStock(10);

        ProductEntity productB = new ProductEntity();
        productB.setProductName("상품B");
        productB.setPrice(2000);
        productB.setStock(0);

        List<ProductEntity> products = List.of(productA, productB);
        List<ProductEntity> saveProducts = productRepository.saveAll(products);
        saveProductsSeq = saveProducts.stream().map(entity -> entity.getProductSeq()).toList();
    }

    @Test
    public void insertOrdersRollback() {
        // when 주문 요청을 만든다.
        OrderItemRequest itemA = new OrderItemRequest(saveProductsSeq.get(0), 5);
        OrderItemRequest itemB = new OrderItemRequest(saveProductsSeq.get(1), 10);

        List<OrderItemRequest> oRequests = List.of(itemA, itemB);
        OrderRequest orderRequest = new OrderRequest(oRequests);

        ErrorCode errorCode = ErrorCode.OUT_OF_STOCK;

        assertThatThrownBy(() -> orderService.insertOrders(orderRequest)).isInstanceOf(CustomException.class)
                .hasMessageContaining(errorCode.getMessage()).extracting("code").isEqualTo(errorCode.getCode());

        // 롤백이 잘되어 주문이 저장되지 않았는 가, 재고가 차감되지 않았는 가
        assertThat(orderRepository.count()).isEqualTo(0);
        Optional<ProductEntity> productA = productRepository.findById(itemA.getProductSeq());
        assertThat(productA.get().getStock()).isEqualTo(10);
    }

    @Test
    public void insertOrdersNotFoundProductSeq() {
        OrderItemRequest itemA = new OrderItemRequest(1_000_000L, 10);
        List<OrderItemRequest> oRequests = List.of(itemA);
        OrderRequest orderRequest = new OrderRequest(oRequests);

        ErrorCode errorCode = ErrorCode.PRODUCT_NOT_FOUND;

        assertThatThrownBy(() -> orderService.insertOrders(orderRequest)).isInstanceOf(CustomException.class)
                .hasMessageContaining(errorCode.getMessage()).extracting("code").isEqualTo(errorCode.getCode());
    }

    @Test
    public void insertOrdersOutOfStockErrors() {
        // when 주문 요청을 만든다.
        OrderItemRequest itemA = new OrderItemRequest(saveProductsSeq.get(0), 5);
        OrderItemRequest itemB = new OrderItemRequest(saveProductsSeq.get(1), 10);

        List<OrderItemRequest> oRequests = List.of(itemA, itemB);
        OrderRequest orderRequest = new OrderRequest(oRequests);

        CustomException e = catchThrowableOfType(CustomException.class, () -> orderService.insertOrders(orderRequest));
        assertThat(e.getCode()).isEqualTo(ErrorCode.OUT_OF_STOCK.getCode());
        assertThat(e.getErrors()).hasSize(1)
                .extracting(FieldErrorResponse::getField)
                .containsExactly("items[1].productSeq");
    }

    
    @Test
    public void inserDuplicationfStockErrors() {
        // when 중복 주문 요청을 만든다.
        OrderItemRequest itemA = new OrderItemRequest(saveProductsSeq.get(0), 6);
        List<OrderItemRequest> oRequests = List.of(itemA, itemA);
        OrderRequest orderRequest = new OrderRequest(oRequests);

        // then
        CustomException e = catchThrowableOfType(CustomException.class, () -> orderService.insertOrders(orderRequest));
        assertThat(e.getCode()).isEqualTo(ErrorCode.OUT_OF_STOCK.getCode());
        assertThat(e.getErrors()).hasSize(1)
                .extracting(FieldErrorResponse::getField)
                .containsExactly("items[1].productSeq");

        Optional<ProductEntity> productA = productRepository.findById(itemA.getProductSeq());
        assertThat(productA.get().getStock()).isEqualTo(10);
    }
}
