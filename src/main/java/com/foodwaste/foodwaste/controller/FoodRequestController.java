
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.FoodRequest;
import com.foodwaste.foodwaste.service.FoodRequestService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/food-requests")
@CrossOrigin(origins = "*")
public class FoodRequestController {

    private final FoodRequestService service;

    public FoodRequestController(FoodRequestService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FoodRequest createRequest(@RequestBody FoodRequest request) {
        return service.createRequest(request);
    }

    @GetMapping
    public List<FoodRequest> getAllRequests() {
        return service.getAllRequests();
    }

    @GetMapping("/{id}")
    public FoodRequest getRequestById(@PathVariable Long id) {
        return service.getRequestById(id);
    }

    @GetMapping("/donor")
    public List<FoodRequest> getRequestsForDonor(@RequestParam String email) {
        return service.getRequestsForDonor(email);
    }

    @GetMapping("/ngo/{ngoId}")
    public List<FoodRequest> getRequestsForNgo(
            @PathVariable Long ngoId,
            @RequestParam(required = false) String email) {
        return service.getRequestsForNgo(ngoId, email);
    }

    @PutMapping("/{id}/approve")
    public FoodRequest approveRequest(
            @PathVariable Long id,
            @RequestBody Map<String, Integer> body) {

        return service.approveRequest(id, body.get("approvedQuantity"));
    }

    @PutMapping("/{id}/reject")
    public FoodRequest rejectRequest(@PathVariable Long id) {
        return service.rejectRequest(id);
    }
}
