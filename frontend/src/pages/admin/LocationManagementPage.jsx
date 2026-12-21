import { useCallback, useEffect, useState, useMemo, useRef } from 'react';
import {
  MapPin, Plus, Crosshair, Users, CheckCircle2, Edit3, X,
  RefreshCw, Search, ExternalLink, Loader2, Navigation2, Info,
} from 'lucide-react';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

const EMPTY_LOC = {
  id: null, locationCode: '', name: '', address: '',
  latitude: '', longitude: '',
  radiusMeters: '30', maxAccuracyMeters: '100', active: true,
};

export default function LocationManagementPage() {
  const [locations, setLocations]       = useState([]);
  const [allEmployees, setAllEmployees] = useState([]);
  const [portalMap, setPortalMap]       = useState({});
  const [selectedLoc, setSelectedLoc]   = useState(null);
  const [form, setForm]                 = useState(EMPTY_LOC);
  const [assignEmpId, setAssignEmpId]   = useState('');
  const [assignLocId, setAssignLocId]   = useState('');
  const [mapKey, setMapKey]             = useState(0);
  const [gpsCapturing, setGpsCapturing] = useState(false);
  // Address search
  const [geoQuery, setGeoQuery]         = useState('');
  const [geoResults, setGeoResults]     = useState([]);
  const [geoLoading, setGeoLoading]     = useState(false);
  const geoDebounce                     = useRef(null);
  const { dark } = useTheme();
  const { showToast } = useToast();

  // ── Derived preview coords ─────────────────────────────────────────────────
  const previewLat = useMemo(() => {
    const v = form.id
      ? parseFloat(form.latitude)
      : (selectedLoc ? selectedLoc.latitude : parseFloat(form.latitude));
    return isNaN(v) ? null : v;
  }, [form.id, form.latitude, selectedLoc]);

  const previewLng = useMemo(() => {
    const v = form.id
      ? parseFloat(form.longitude)
      : (selectedLoc ? selectedLoc.longitude : parseFloat(form.longitude));
    return isNaN(v) ? null : v;
  }, [form.id, form.longitude, selectedLoc]);

  const hasCoords = previewLat !== null && previewLng !== null;

  const osmUrl = hasCoords
    ? `https://www.openstreetmap.org/export/embed.html?bbox=${(previewLng - 0.003).toFixed(7)}%2C${(previewLat - 0.003).toFixed(7)}%2C${(previewLng + 0.003).toFixed(7)}%2C${(previewLat + 0.003).toFixed(7)}&layer=mapnik&marker=${previewLat.toFixed(7)}%2C${previewLng.toFixed(7)}`
    : null;

  const googleUrl = hasCoords
    ? `https://www.google.com/maps?q=${previewLat},${previewLng}&z=17`
    : null;

  // ── Load all data ──────────────────────────────────────────────────────────
  const loadAll = useCallback(async () => {
    try {
      const [locs, emps, unified] = await Promise.all([
        apiFetch('/api/admin/emp-mgmt/locations'),
        apiFetch('/api/employees'),
        apiFetch('/api/admin/emp-mgmt/employees', { skipAuthRedirect: true }).catch(() => []),
      ]);
      const locsArr = Array.isArray(locs) ? locs : [];
      setLocations(locsArr);
      setAllEmployees(Array.isArray(emps) ? emps : []);
      const pMap = {};
      if (Array.isArray(unified)) unified.forEach((u) => { pMap[u.externalEmployeeId] = u; });
      setPortalMap(pMap);
      if (locsArr.length > 0) {
        setSelectedLoc((p) => p ?? locsArr[0]);
        setAssignLocId((p) => p || String(locsArr[0].id));
      }
    } catch (err) { showToast(err.message, 'error'); }
  }, [showToast]);

  useEffect(() => { loadAll(); }, [loadAll]);

  // ── Nominatim geocoding (free, no API key) ─────────────────────────────────
  const searchAddress = useCallback(async (q) => {
    if (!q || q.trim().length < 3) { setGeoResults([]); return; }
    setGeoLoading(true);
    try {
      const r = await fetch(
        `https://nominatim.openstreetmap.org/search?format=json&q=${encodeURIComponent(q)}&limit=6&addressdetails=1`,
        { headers: { 'Accept-Language': 'en' } }
      );
      const d = await r.json();
      setGeoResults(Array.isArray(d) ? d : []);
    } catch { setGeoResults([]); }
    finally { setGeoLoading(false); }
  }, []);

  const handleGeoInput = (e) => {
    const v = e.target.value;
    setGeoQuery(v);
    clearTimeout(geoDebounce.current);
    geoDebounce.current = setTimeout(() => searchAddress(v), 600);
  };

  const pickResult = (r) => {
    const lat = parseFloat(r.lat).toFixed(7);
    const lng = parseFloat(r.lon).toFixed(7);
    setForm((f) => ({ ...f, latitude: lat, longitude: lng, address: r.display_name }));
    setGeoQuery('');
    setGeoResults([]);
    setMapKey((k) => k + 1);
    showToast(`Location set to: ${r.display_name.substring(0, 70)}`);
  };

  // ── Capture current GPS ────────────────────────────────────────────────────
  const captureGps = () => {
    if (!navigator.geolocation) { showToast('Geolocation is not supported by this browser.', 'error'); return; }
    setGpsCapturing(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = pos.coords.latitude.toFixed(7);
        const lng = pos.coords.longitude.toFixed(7);
        setForm((f) => ({ ...f, latitude: lat, longitude: lng }));
        setMapKey((k) => k + 1);
        // Auto reverse-geocode the address
        fetch(`https://nominatim.openstreetmap.org/reverse?format=json&lat=${lat}&lon=${lng}`)
          .then((r) => r.json())
          .then((d) => { if (d?.display_name) setForm((f) => ({ ...f, address: d.display_name })); })
          .catch(() => {});
        showToast(`GPS captured: ${lat}, ${lng}  (accuracy ±${Math.round(pos.coords.accuracy)}m)`);
        setGpsCapturing(false);
      },
      (err) => {
        setGpsCapturing(false);
        const msg = err.code === 1
          ? 'Location permission denied. Allow location access in your browser settings.'
          : err.message || 'Could not get location.';
        showToast(msg, 'error');
      },
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }
    );
  };

  // ── Save location ──────────────────────────────────────────────────────────
  const handleSaveLocation = async (e) => {
    e.preventDefault();
    const lat = parseFloat(form.latitude);
    const lng = parseFloat(form.longitude);
    if (isNaN(lat) || isNaN(lng)) {
      showToast('Please set coordinates first — use GPS capture or address search.', 'error');
      return;
    }
    try {
      const payload = {
        locationCode:      form.locationCode.trim().toUpperCase(),
        name:              form.name.trim(),
        address:           form.address.trim(),
        latitude:          lat,
        longitude:         lng,
        radiusMeters:      parseFloat(form.radiusMeters)      || 30,
        maxAccuracyMeters: parseFloat(form.maxAccuracyMeters) || 100,
        active:            form.active,
      };
      let saved;
      if (form.id) {
        saved = await apiFetch(`/api/admin/emp-mgmt/locations/${form.id}`, { method: 'PUT',  body: JSON.stringify(payload) });
        showToast('Workplace location updated.');
      } else {
        saved = await apiFetch('/api/admin/emp-mgmt/locations',              { method: 'POST', body: JSON.stringify(payload) });
        showToast('Workplace location created.');
      }
      setSelectedLoc(saved);
      setMapKey((k) => k + 1);
      setForm(EMPTY_LOC);
      await loadAll();
    } catch (err) { showToast(err.message, 'error'); }
  };

  // ── Assign employee ────────────────────────────────────────────────────────
  const handleAssignEmployee = async (e) => {
    e.preventDefault();
    if (!assignEmpId || !assignLocId) return;
    const portal = portalMap[assignEmpId];
    if (!portal?.portalEmployeeId) {
      showToast('This employee has no portal account. Create one in Employee Access first.', 'error');
      return;
    }
    try {
      await apiFetch('/api/admin/emp-mgmt/locations/assign-employee', {
        method: 'POST',
        body: JSON.stringify({ subjectId: portal.portalEmployeeId, locationId: Number(assignLocId) }),
      });
      const empName = allEmployees.find((e) => e.id === assignEmpId)?.name || portal.portalEmployeeId;
      const locName = locations.find((l) => String(l.id) === assignLocId)?.name || assignLocId;
      showToast(`${empName} assigned to ${locName}.`);
      await loadAll();
    } catch (err) { showToast(err.message, 'error'); }
  };

  const setMyOffice = async (locId) => {
    try {
      await apiFetch('/api/admin/emp-mgmt/locations/assign-admin-self', {
        method: 'POST', body: JSON.stringify({ locationId: locId }),
      });
      showToast('Set as your office for My Attendance GPS check-in.');
    } catch (err) { showToast(err.message, 'error'); }
  };

  // ── Styles ─────────────────────────────────────────────────────────────────
  const card = dark
    ? 'bg-slate-900/80 border-slate-700/80 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-900 shadow-sm';
  const inp  = dark
    ? 'w-full px-3 py-2 rounded-xl border border-slate-600 bg-slate-950 text-white placeholder:text-slate-500 text-sm outline-none focus:ring-2 focus:ring-cyan-500/40'
    : 'w-full px-3 py-2 rounded-xl border border-slate-300 bg-white text-slate-900 placeholder:text-slate-400 text-sm outline-none focus:ring-2 focus:ring-cyan-500/30';
  const lbl  = `block mb-1 text-xs font-medium ${dark ? 'text-slate-400' : 'text-slate-600'}`;
  const H    = dark ? 'text-white' : 'text-slate-900';
  const S    = dark ? 'text-slate-400' : 'text-slate-500';

  return (
    <div className="space-y-6">

      {/* ── Page header ──────────────────────────────────────────────────────── */}
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className={`text-xl sm:text-2xl font-bold flex items-center gap-2 ${H}`}>
            <MapPin className="w-6 h-6 text-cyan-400 shrink-0" />
            Location &amp; Geofence Management
          </h1>
          <p className={`text-xs mt-0.5 ${S}`}>
            Define workplace GPS coordinates, geofence radius, and assign employees to offices.
          </p>
        </div>
        <button onClick={loadAll} className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border text-xs cursor-pointer ${dark ? 'border-slate-600 text-slate-300 hover:bg-slate-800' : 'border-slate-300 text-slate-600 hover:bg-slate-50'}`}>
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {/* ── How geofence works info box ──────────────────────────────────────── */}
      <div className={`rounded-2xl border p-4 ${dark ? 'border-cyan-900/60 bg-cyan-950/30' : 'border-cyan-200 bg-cyan-50'}`}>
        <div className="flex gap-3">
          <Info className="w-5 h-5 text-cyan-400 shrink-0 mt-0.5" />
          <div>
            <p className={`text-sm font-semibold mb-1 ${dark ? 'text-cyan-300' : 'text-cyan-800'}`}>
              How the 30-metre Geofence Works
            </p>
            <ol className={`text-xs space-y-1 list-decimal list-inside ${dark ? 'text-slate-300' : 'text-slate-700'}`}>
              <li>Employee opens the portal and clicks <strong>MARK CHECK-IN</strong>.</li>
              <li>Browser requests the device GPS location (latitude, longitude, accuracy).</li>
              <li>Browser sends only the raw coordinates to the server — <strong>no distance is calculated in the browser</strong>.</li>
              <li>Server looks up the employee's assigned workplace coordinates from the database.</li>
              <li>Server calculates the Haversine great-circle distance between the two points.</li>
              <li>If distance &le; geofence radius <em>and</em> GPS accuracy &le; max allowed accuracy → attendance is recorded as <strong>GPS_VERIFIED</strong>.</li>
              <li>If outside the zone → check-in is rejected with the exact distance shown to the employee.</li>
            </ol>
          </div>
        </div>
      </div>

      {/* ── Add / Edit + Map side by side ────────────────────────────────────── */}
      <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">

        {/* Left — Form ─────────────────────────────────────────────────────── */}
        <div className={`rounded-2xl border p-5 ${card}`}>
          <div className="flex items-center justify-between mb-5">
            <h3 className={`text-sm font-semibold ${H}`}>
              {form.id ? 'Edit Workplace Location' : 'Add Workplace Location'}
            </h3>
            {form.id && (
              <button type="button" onClick={() => { setForm(EMPTY_LOC); }}
                className={`p-1.5 rounded-lg border cursor-pointer ${dark ? 'border-slate-600 text-slate-400 hover:bg-slate-800' : 'border-slate-300 text-slate-500 hover:bg-slate-100'}`}>
                <X className="w-4 h-4" />
              </button>
            )}
          </div>

          {/* Two method buttons */}
          <div className="grid grid-cols-2 gap-3 mb-5">
            <button type="button" onClick={captureGps} disabled={gpsCapturing}
              className={`flex flex-col items-center gap-1.5 p-3.5 rounded-2xl border-2 cursor-pointer transition ${
                dark ? 'border-cyan-500/50 bg-cyan-500/10 hover:bg-cyan-500/20 text-cyan-300' : 'border-cyan-400 bg-cyan-50 hover:bg-cyan-100 text-cyan-700'
              } disabled:opacity-50 disabled:cursor-not-allowed`}>
              {gpsCapturing
                ? <Loader2 className="w-5 h-5 animate-spin" />
                : <Crosshair className="w-5 h-5" />}
              <span className="text-xs font-semibold">Use Current GPS</span>
              <span className={`text-[11px] text-center ${dark ? 'text-slate-400' : 'text-slate-500'}`}>
                Capture the current device location
              </span>
            </button>

            <div className={`flex flex-col items-center gap-1.5 p-3.5 rounded-2xl border-2 ${
              dark ? 'border-indigo-500/50 bg-indigo-500/10 text-indigo-300' : 'border-indigo-300 bg-indigo-50 text-indigo-700'
            }`}>
              <Navigation2 className="w-5 h-5" />
              <span className="text-xs font-semibold">Search an Address</span>
              <span className={`text-[11px] text-center ${dark ? 'text-slate-400' : 'text-slate-500'}`}>
                Search address or place name below
              </span>
            </div>
          </div>

          {/* Address search */}
          <div className="mb-4 relative">
            <label className={lbl}>Search by Address / Village / Pincode / District</label>
            <div className="relative">
              <Search className="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                value={geoQuery}
                onChange={handleGeoInput}
                placeholder="e.g. Tirunelveli, 627001, MG Road, Anna Nagar…"
                className={`${inp} pl-9 pr-9`}
              />
              {geoLoading && <Loader2 className="w-4 h-4 absolute right-3 top-1/2 -translate-y-1/2 text-cyan-400 animate-spin" />}
            </div>
            {geoResults.length > 0 && (
              <div className={`absolute left-0 right-0 mt-1 z-30 rounded-xl border overflow-hidden shadow-xl ${dark ? 'border-slate-700 bg-slate-900' : 'border-slate-200 bg-white'}`}>
                {geoResults.map((r, i) => (
                  <button key={r.place_id} type="button" onClick={() => pickResult(r)}
                    className={`w-full text-left px-3.5 py-2.5 text-xs flex items-start gap-2.5 cursor-pointer transition ${
                      i > 0 ? (dark ? 'border-t border-slate-700/70' : 'border-t border-slate-100') : ''
                    } ${dark ? 'hover:bg-slate-800' : 'hover:bg-slate-50'}`}>
                    <MapPin className="w-3.5 h-3.5 text-cyan-400 shrink-0 mt-0.5" />
                    <span className="min-w-0">
                      <span className={`font-semibold block truncate ${H}`}>{r.name || r.display_name.split(',')[0]}</span>
                      <span className={`block truncate ${S}`}>{r.display_name}</span>
                      <span className="font-mono text-cyan-500 text-[10px]">
                        {parseFloat(r.lat).toFixed(5)}, {parseFloat(r.lon).toFixed(5)}
                      </span>
                    </span>
                  </button>
                ))}
              </div>
            )}
          </div>

          {/* Form fields */}
          <form onSubmit={handleSaveLocation} className="space-y-3">
            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className={lbl}>Location Code *</label>
                <input required value={form.locationCode} onChange={(e) => setForm({ ...form, locationCode: e.target.value })} placeholder="BR001" className={inp} />
              </div>
              <div>
                <label className={lbl}>Location Name *</label>
                <input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="Main Office" className={inp} />
              </div>
            </div>

            <div>
              <label className={lbl}>Address</label>
              <input value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} placeholder="Office address (auto-filled from GPS/search)" className={inp} />
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className={lbl}>Latitude *</label>
                <input required type="number" step="any" min="-90" max="90"
                  value={form.latitude}
                  placeholder="8.xxxxxxx"
                  onChange={(e) => { setForm({ ...form, latitude: e.target.value }); setMapKey((k) => k + 1); }}
                  className={inp} />
              </div>
              <div>
                <label className={lbl}>Longitude *</label>
                <input required type="number" step="any" min="-180" max="180"
                  value={form.longitude}
                  placeholder="77.xxxxxxx"
                  onChange={(e) => { setForm({ ...form, longitude: e.target.value }); setMapKey((k) => k + 1); }}
                  className={inp} />
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className={lbl}>Geofence Radius (metres)</label>
                <div className="relative">
                  <input required type="number" min="10" max="5000" value={form.radiusMeters}
                    onChange={(e) => setForm({ ...form, radiusMeters: e.target.value })}
                    className={inp} />
                  <span className={`absolute right-3 top-1/2 -translate-y-1/2 text-xs pointer-events-none ${S}`}>m</span>
                </div>
                <p className={`text-[10px] mt-0.5 ${S}`}>Employee must be within this distance</p>
              </div>
              <div>
                <label className={lbl}>Max GPS Accuracy (metres)</label>
                <div className="relative">
                  <input required type="number" min="10" max="1000" value={form.maxAccuracyMeters}
                    onChange={(e) => setForm({ ...form, maxAccuracyMeters: e.target.value })}
                    className={inp} />
                  <span className={`absolute right-3 top-1/2 -translate-y-1/2 text-xs pointer-events-none ${S}`}>m</span>
                </div>
                <p className={`text-[10px] mt-0.5 ${S}`}>Reject if device GPS accuracy is worse than this</p>
              </div>
            </div>

            <div className="flex items-center justify-between pt-1 border-t border-slate-500/20">
              <label className={`inline-flex items-center gap-2 text-xs cursor-pointer ${dark ? 'text-slate-300' : 'text-slate-700'}`}>
                <input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} className="accent-cyan-500" />
                Location Active
              </label>
              <button type="submit"
                className="inline-flex items-center gap-1.5 px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer">
                <Plus className="w-3.5 h-3.5" />
                {form.id ? 'Update Location' : 'Save Location'}
              </button>
            </div>
          </form>
        </div>

        {/* Right — Map ─────────────────────────────────────────────────────── */}
        <div className={`rounded-2xl border p-5 flex flex-col ${card}`}>
          <div className="flex items-start justify-between mb-3">
            <div>
              <h3 className={`text-sm font-semibold ${H}`}>Interactive Geofence Map</h3>
              <p className={`text-xs mt-0.5 ${S}`}>
                {hasCoords
                  ? (selectedLoc?.name ? `${selectedLoc.name} · ${selectedLoc.radiusMeters}m radius` : 'Coordinates preview')
                  : 'Use GPS or address search to set a location'}
              </p>
            </div>
            <div className="flex items-center gap-2 flex-wrap justify-end">
              {hasCoords && (
                <>
                  <span className={`text-[11px] font-mono px-2 py-0.5 rounded-full border shrink-0 ${dark ? 'bg-emerald-500/15 border-emerald-500/30 text-emerald-400' : 'bg-emerald-50 border-emerald-300 text-emerald-700'}`}>
                    {previewLat.toFixed(5)}, {previewLng.toFixed(5)}
                  </span>
                  <a href={googleUrl} target="_blank" rel="noreferrer"
                    className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border text-[11px] cursor-pointer font-medium ${dark ? 'border-blue-500/40 bg-blue-500/10 text-blue-400 hover:bg-blue-500/20' : 'border-blue-300 bg-blue-50 text-blue-700 hover:bg-blue-100'}`}>
                    <ExternalLink className="w-3 h-3" /> Google Maps
                  </a>
                </>
              )}
            </div>
          </div>

          <div className={`relative flex-1 min-h-[320px] rounded-xl overflow-hidden border ${dark ? 'border-slate-700' : 'border-slate-200'}`}>
            {hasCoords && osmUrl ? (
              <iframe
                key={`map-${mapKey}-${previewLat?.toFixed(5)}-${previewLng?.toFixed(5)}`}
                title="Workplace Geofence Map"
                src={osmUrl}
                className="w-full h-full min-h-[320px] border-0"
                loading="lazy"
              />
            ) : (
              <div className={`w-full h-full min-h-[320px] flex flex-col items-center justify-center gap-3 ${dark ? 'bg-slate-950 text-slate-500' : 'bg-slate-50 text-slate-400'}`}>
                <MapPin className="w-10 h-10 opacity-30" />
                <p className="text-sm text-center px-6">
                  Set a location using the GPS button or address search to preview the map here.
                </p>
              </div>
            )}
          </div>
          <p className={`text-[10px] mt-1.5 text-center ${S}`}>
            Powered by OpenStreetMap · Click a saved location card below to preview it · Google Maps link verifies in satellite view
          </p>
        </div>
      </div>

      {/* ── Assign Employee to Workplace ──────────────────────────────────────── */}
      <div className={`rounded-2xl border p-5 ${card}`}>
        <h3 className={`text-sm font-semibold flex items-center gap-2 mb-1 ${H}`}>
          <Users className="w-4 h-4 text-cyan-400" /> Assign Employee to Workplace
        </h3>
        <p className={`text-xs mb-4 ${S}`}>
          Only employees with a portal account can be assigned. The backend enforces the geofence — employees cannot spoof their location.
        </p>
        <form onSubmit={handleAssignEmployee} className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-end">
          <div>
            <label className={lbl}>Select Employee *</label>
            <select required value={assignEmpId} onChange={(e) => setAssignEmpId(e.target.value)} className={inp}>
              <option value="">— Choose Employee —</option>
              {allEmployees.map((emp) => {
                const portal = portalMap[emp.id];
                const hasPortal = !!portal?.hasPortalAccount;
                const curLoc = portal?.assignedLocation?.name;
                return (
                  <option key={emp.id} value={emp.id} disabled={!hasPortal}>
                    {emp.empCode} · {emp.name}
                    {hasPortal ? ` (${curLoc ? '📍 ' + curLoc : 'Unassigned'})` : ' — no portal account'}
                  </option>
                );
              })}
            </select>
          </div>
          <div>
            <label className={lbl}>Target Workplace *</label>
            <select required value={assignLocId} onChange={(e) => setAssignLocId(e.target.value)} className={inp}>
              <option value="">— Choose Location —</option>
              {locations.map((l) => (
                <option key={l.id} value={l.id}>{l.name} ({l.radiusMeters}m radius)</option>
              ))}
            </select>
          </div>
          <button type="submit"
            className="px-4 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 hover:from-cyan-400 hover:to-blue-500 text-white text-xs font-semibold cursor-pointer">
            Assign Workplace
          </button>
        </form>
      </div>

      {/* ── Configured Workplaces List ─────────────────────────────────────────── */}
      <div className={`rounded-2xl border p-5 ${card}`}>
        <h3 className={`text-sm font-semibold mb-3 ${H}`}>Configured Workplaces ({locations.length})</h3>
        {locations.length === 0 ? (
          <p className={`text-xs py-8 text-center ${S}`}>No workplaces configured yet. Use the form above to add one.</p>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {locations.map((loc) => {
              const isSel = selectedLoc?.id === loc.id;
              return (
                <div key={loc.id}
                  onClick={() => { setSelectedLoc(loc); setMapKey((k) => k + 1); }}
                  className={`rounded-xl border p-4 cursor-pointer transition ${
                    isSel
                      ? 'border-cyan-500/70 bg-cyan-500/10'
                      : dark ? 'border-slate-700 hover:border-slate-600 hover:bg-slate-800/40'
                      : 'border-slate-200 hover:border-slate-300 hover:bg-slate-50'
                  }`}
                >
                  {/* Header row */}
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <span className={`text-[11px] font-mono px-2 py-0.5 rounded ${dark ? 'bg-cyan-500/15 text-cyan-400' : 'bg-cyan-50 text-cyan-700 border border-cyan-200'}`}>
                        {loc.locationCode}
                      </span>
                      <h4 className={`font-semibold text-sm mt-1.5 ${H}`}>{loc.name}</h4>
                      <p className={`text-xs mt-0.5 truncate ${S}`}>{loc.address || 'No address set'}</p>
                    </div>
                    {/* Action buttons */}
                    <div className="flex gap-1.5 shrink-0 flex-wrap justify-end">
                      <a href={`https://www.google.com/maps?q=${loc.latitude},${loc.longitude}&z=17`}
                        target="_blank" rel="noreferrer"
                        onClick={(e) => e.stopPropagation()}
                        className={`p-1.5 rounded-lg border cursor-pointer ${dark ? 'border-slate-600 text-slate-400 hover:bg-slate-700' : 'border-slate-300 text-slate-500 hover:bg-slate-100'}`}
                        title="Open in Google Maps">
                        <ExternalLink className="w-3.5 h-3.5" />
                      </a>
                      <button type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setForm({
                            id: loc.id,
                            locationCode: loc.locationCode,
                            name: loc.name,
                            address: loc.address || '',
                            latitude: String(loc.latitude),
                            longitude: String(loc.longitude),
                            radiusMeters: String(loc.radiusMeters),
                            maxAccuracyMeters: String(loc.maxAccuracyMeters),
                            active: loc.active,
                          });
                          setSelectedLoc(loc);
                          setMapKey((k) => k + 1);
                          window.scrollTo({ top: 0, behavior: 'smooth' });
                        }}
                        className={`p-1.5 rounded-lg border cursor-pointer ${dark ? 'border-blue-500/30 text-blue-400 hover:bg-blue-500/15' : 'border-blue-300 text-blue-600 hover:bg-blue-50'}`}
                        title="Edit">
                        <Edit3 className="w-3.5 h-3.5" />
                      </button>
                      <button type="button"
                        onClick={(e) => { e.stopPropagation(); setMyOffice(loc.id); }}
                        className={`inline-flex items-center gap-1 px-2 py-1 rounded-lg border text-[11px] cursor-pointer ${dark ? 'border-emerald-500/30 text-emerald-400 hover:bg-emerald-500/15' : 'border-emerald-400 text-emerald-700 hover:bg-emerald-50'}`}
                        title="Set as your office for self-attendance">
                        <CheckCircle2 className="w-3 h-3" /> Set My Office
                      </button>
                    </div>
                  </div>

                  {/* Stats row */}
                  <div className={`flex flex-wrap gap-3 text-[11px] mt-3 font-mono ${S}`}>
                    <span>📍 {Number(loc.latitude).toFixed(5)}, {Number(loc.longitude).toFixed(5)}</span>
                    <span>Geofence: <strong>{loc.radiusMeters}m</strong></span>
                    <span>Max accuracy: {loc.maxAccuracyMeters}m</span>
                    <span className={loc.active
                      ? (dark ? 'text-emerald-400' : 'text-emerald-600')
                      : (dark ? 'text-rose-400' : 'text-rose-600')}>
                      {loc.active ? '● Active' : '○ Inactive'}
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

    </div>
  );
}
