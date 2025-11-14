# WarehouseApi

All URIs are relative to *https://api.example.com/v1*

| Method | HTTP request | Description |
|------------- | ------------- | -------------|
| [**reserveInventory**](WarehouseApi.md#reserveInventory) | **POST** /warehouse/reserve | Reserve product inventory |
| [**shipProduct**](WarehouseApi.md#shipProduct) | **POST** /warehouse/ship | Ship product |


<a id="reserveInventory"></a>
# **reserveInventory**
> reserveInventory(reserveInventoryRequest)

Reserve product inventory

Reserve a specified quantity of a product in the warehouse

### Example
```java
// Import classes:
import org.openapitools.client.ApiClient;
import org.openapitools.client.ApiException;
import org.openapitools.client.Configuration;
import org.openapitools.client.auth.*;
import org.openapitools.client.models.*;
import org.openapitools.client.api.WarehouseApi;

public class Example {
  public static void main(String[] args) {
    ApiClient defaultClient = Configuration.getDefaultApiClient();
    defaultClient.setBasePath("https://api.example.com/v1");
    
    // Configure API key authorization: ApiKeyAuth
    ApiKeyAuth ApiKeyAuth = (ApiKeyAuth) defaultClient.getAuthentication("ApiKeyAuth");
    ApiKeyAuth.setApiKey("YOUR API KEY");
    // Uncomment the following line to set a prefix for the API key, e.g. "Token" (defaults to null)
    //ApiKeyAuth.setApiKeyPrefix("Token");

    // Configure HTTP bearer authorization: BearerAuth
    HttpBearerAuth BearerAuth = (HttpBearerAuth) defaultClient.getAuthentication("BearerAuth");
    BearerAuth.setBearerToken("BEARER TOKEN");

    WarehouseApi apiInstance = new WarehouseApi(defaultClient);
    ReserveInventoryRequest reserveInventoryRequest = new ReserveInventoryRequest(); // ReserveInventoryRequest | 
    try {
      apiInstance.reserveInventory(reserveInventoryRequest);
    } catch (ApiException e) {
      System.err.println("Exception when calling WarehouseApi#reserveInventory");
      System.err.println("Status code: " + e.getCode());
      System.err.println("Reason: " + e.getResponseBody());
      System.err.println("Response headers: " + e.getResponseHeaders());
      e.printStackTrace();
    }
  }
}
```

### Parameters

| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **reserveInventoryRequest** | [**ReserveInventoryRequest**](ReserveInventoryRequest.md)|  | |

### Return type

null (empty response body)

### Authorization

[ApiKeyAuth](../README.md#ApiKeyAuth), [BearerAuth](../README.md#BearerAuth)

### HTTP request headers

 - **Content-Type**: application/json
 - **Accept**: application/json

### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | Inventory reserved successfully |  -  |
| **400** | Invalid input data or insufficient inventory |  -  |
| **404** | Product not found |  -  |
| **500** | Internal server error |  -  |

<a id="shipProduct"></a>
# **shipProduct**
> shipProduct(shipProductRequest)

Ship product

Process shipping for a specified quantity of a product

### Example
```java
// Import classes:
import org.openapitools.client.ApiClient;
import org.openapitools.client.ApiException;
import org.openapitools.client.Configuration;
import org.openapitools.client.auth.*;
import org.openapitools.client.models.*;
import org.openapitools.client.api.WarehouseApi;

public class Example {
  public static void main(String[] args) {
    ApiClient defaultClient = Configuration.getDefaultApiClient();
    defaultClient.setBasePath("https://api.example.com/v1");
    
    // Configure API key authorization: ApiKeyAuth
    ApiKeyAuth ApiKeyAuth = (ApiKeyAuth) defaultClient.getAuthentication("ApiKeyAuth");
    ApiKeyAuth.setApiKey("YOUR API KEY");
    // Uncomment the following line to set a prefix for the API key, e.g. "Token" (defaults to null)
    //ApiKeyAuth.setApiKeyPrefix("Token");

    // Configure HTTP bearer authorization: BearerAuth
    HttpBearerAuth BearerAuth = (HttpBearerAuth) defaultClient.getAuthentication("BearerAuth");
    BearerAuth.setBearerToken("BEARER TOKEN");

    WarehouseApi apiInstance = new WarehouseApi(defaultClient);
    ShipProductRequest shipProductRequest = new ShipProductRequest(); // ShipProductRequest | 
    try {
      apiInstance.shipProduct(shipProductRequest);
    } catch (ApiException e) {
      System.err.println("Exception when calling WarehouseApi#shipProduct");
      System.err.println("Status code: " + e.getCode());
      System.err.println("Reason: " + e.getResponseBody());
      System.err.println("Response headers: " + e.getResponseHeaders());
      e.printStackTrace();
    }
  }
}
```

### Parameters

| Name | Type | Description  | Notes |
|------------- | ------------- | ------------- | -------------|
| **shipProductRequest** | [**ShipProductRequest**](ShipProductRequest.md)|  | |

### Return type

null (empty response body)

### Authorization

[ApiKeyAuth](../README.md#ApiKeyAuth), [BearerAuth](../README.md#BearerAuth)

### HTTP request headers

 - **Content-Type**: application/json
 - **Accept**: application/json

### HTTP response details
| Status code | Description | Response headers |
|-------------|-------------|------------------|
| **204** | Product shipped successfully |  -  |
| **400** | Invalid input data or insufficient reserved inventory |  -  |
| **404** | Product not found |  -  |
| **500** | Internal server error |  -  |

