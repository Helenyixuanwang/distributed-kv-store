package org.openapitools.client;

import org.openapitools.client.api.ProductApi;
import org.openapitools.client.model.Product;

public class ApiClientTest {
    public static void main(String[] strings) {

        ApiClient apiClient = new ApiClient();
        apiClient.setBasePath("http://localhost:8080/v1");
        apiClient.setVerifyingSsl(false);

        ProductApi productApi = new ProductApi(apiClient);
        Product product = new Product();
        product.productId(2134);

        productApi.createProduct(product);


    }
}
