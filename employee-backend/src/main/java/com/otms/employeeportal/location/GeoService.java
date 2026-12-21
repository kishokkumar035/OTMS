package com.otms.employeeportal.location;

import com.otms.employeeportal.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class GeoService {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    /**
     * Validates coordinates and computes Haversine great-circle distance in metres.
     */
    public double calculateHaversineDistanceMeters(double lat1, double lon1, double lat2, double lon2) {
        validateCoordinates(lat1, lon1);
        validateCoordinates(lat2, lon2);

        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(radLat1) * Math.cos(radLat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round(EARTH_RADIUS_METERS * c * 100.0) / 100.0;
    }

    public void validateCoordinates(double latitude, double longitude) {
        if (Double.isNaN(latitude) || Double.isNaN(longitude)
                || Double.isInfinite(latitude) || Double.isInfinite(longitude)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GPS", "Invalid GPS coordinates submitted.");
        }
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GPS", "Coordinates are out of valid geographic bounds.");
        }
        if (Math.abs(latitude) < 0.0001 && Math.abs(longitude) < 0.0001) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GPS", "GPS coordinates (0, 0) are invalid.");
        }
    }
}
