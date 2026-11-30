import cv2
import numpy as np

doc = cv2.imread("document.jpg")
if doc is None:
    raise SystemExit("Could not load document pictures.")
ratio = doc.shape[0] /750
img = cv2.resize(doc, (int(doc.shape[1] / ratio), 750))

# cv2.imshow("Original document", img)
# cv2.waitKey(0)

gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
blur = cv2.GaussianBlur(gray, (5, 5), 0)
edges = cv2.Canny(blur, 30, 100)
edges = cv2.dilate(edges, np.ones((5, 5), np.uint8))

_, mask = cv2.threshold(blur, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
def find_page(binary):
    contours, _ = cv2.findContours(binary, cv2.RETR_LIST, cv2.CHAIN_APPROX_SIMPLE)
    area = binary.shape[0] * binary.shape[1]
    for c in sorted(contours, key=cv2.contourArea, reverse=True):
        hull = cv2.convexHull(c)
        if not 0.1 * area < cv2.contourArea(hull) < 0.95 * area:
            continue     
        peri = cv2.arcLength(hull, True)
        for eps in (0.02, 0.03, 0.05):
            approx = cv2.approxPolyDP(hull, eps * peri, True)
            if len(approx) == 4:
                return approx
    return None

page = find_page(edges)
if page is None:
    page = find_page(mask)

if page is None:
    cv2.imshow("Edges", edges)
    cv2.imshow("Mask", mask)
    cv2.waitKey(0)
    raise SystemExit("No page found")

outline = img.copy()
cv2.drawContours(outline, [page], -1, (0, 255, 0), 2)
# cv2.imshow("3 Page", outline)
# cv2.waitKey(0)

def order_points(pts):
    s = pts.sum(axis=1)              
    d = np.diff(pts, axis=1).ravel()   
    return np.array([pts[s.argmin()],   
                     pts[d.argmin()], 
                     pts[s.argmax()],  
                     pts[d.argmax()]], 
                    dtype="float32")

corners = order_points(page.reshape(4, 2) * ratio)
tl, tr, br, bl = corners
w = int(max(np.linalg.norm(tr - tl), np.linalg.norm(br - bl)))
h = int(max(np.linalg.norm(bl - tl), np.linalg.norm(br - tr)))

target = np.array([[0, 0], [w-1, 0], [w-1, h-1], [0, h-1]], dtype="float32")
M = cv2.getPerspectiveTransform(corners, target)
flat = cv2.warpPerspective(doc, M, (w, h))

# cv2.namedWindow("4 Flat", cv2.WINDOW_NORMAL)
# cv2.imshow("4 Flat", flat)
# cv2.waitKey(0)

flat_gray = cv2.cvtColor(flat, cv2.COLOR_BGR2GRAY)
scanned = cv2.adaptiveThreshold(flat_gray, 255,
    cv2.ADAPTIVE_THRESH_GAUSSIAN_C, cv2.THRESH_BINARY, 51, 15)

 
# cv2.namedWindow("5 Scanned", cv2.WINDOW_NORMAL)
# cv2.imshow("5 Scanned", scanned)
cv2.waitKey(0)
cv2.destroyAllWindows()