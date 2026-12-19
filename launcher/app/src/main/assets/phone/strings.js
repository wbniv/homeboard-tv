'use strict';
window.PhoneStrings = {
 en:{
  touchLayoutHelp:'Arrange the tablet’s dashboard, then review and update it. Your changes remain here until you update or discard them.',touchSmall:'Small',touchRegular:'Regular',touchWide:'Wide',touchUpdate:'Update tablet',touchDiscard:'Discard arrangement',touchConflict:'The arrangement changed on the tablet. Discard this draft and arrange it again using the latest version.',
  androidWidget:'Android app widget',androidSetup:'Add and configure Android widgets on the TV/device. You can move, resize or remove configured widgets here.',unsupportedWidget:'Widget not supported by this Homeboard version',
  providers:'Get wallpaper providers',providerFor:'Providers for {tv}',providerHelp:'Install a separate app. In Google Play choose the TV yourself; pairing does not select a TV in Google Play. Availability depends on account and region. Installing never changes the background. Store availability does not establish safety or Homeboard compatibility.',providerInstalled:'Installed on this TV · {version}',providerMissing:'Not installed on this TV',providerPlay:'Open Google Play',providerPublisher:'Open publisher page',providerOnTV:'On this TV: Settings → Appearance → Background → Get providers → Configure / Preview. Then choose Use background.',

  addTVIcon:'Add TV to home screen',iconName:'Icon name',shortcutFor:'Make a shortcut for {tv}.',shortcutAndroid:'Android Chrome: open the browser menu → Add to home screen → Create shortcut → Add.',shortcutIPhone:'iPhone Safari: Share → Add to Home Screen → Add.',shortcutReconnect:'To use the icon later, open Configure from phone on this TV first, then tap the icon and approve the connection. If the TV address changes, scan its current QR code and make the shortcut again.',shortcutWrongTV:'This shortcut belongs to another TV. Scan the current TV QR code.',

  positionFixed:'Position: Top bar · Fixed',topBar:'Top bar',fixedSlot:'Fixed',dashboard:'Dashboard',fixedHelp:'World clock stays beside Settings. Change its cities here.',
  app:'Homeboard', overview:'Your dashboard', connected:'Connected', disconnected:'Disconnected', tv:'TV', yourTV:'your TV', back:'Back',
  connect:'Start editing', waiting:'Allow phone editing on {tv}', match:'Check code {code} on the TV, then choose Allow.',
  network:'Use your trusted home Wi-Fi. Keep Homeboard open on the TV.', reconnect:'Reconnect to {tv}', expired:'Editing access ended. Open Configure from phone on {tv}, then reconnect. Your draft is kept.',
  changeTV:'Connect another TV', changeTVHelp:'End this session, then scan the other TV’s QR code. Your draft stays with this TV.', done:'Done editing', ended:'Editing ended. Your draft is kept in this tab.', help:'Connection help', helpText:'Use the same home network. Guest Wi-Fi or a browser local-network denial may block access. This local connection is unencrypted.',
  tap:'Tap a card to change it', arrange:'Arrange dashboard', add:'Add widget', addApps:'Add apps', addSelected:'Add selected apps', rain:'Rain', calendar:'Calendar', air:'Air quality', favorites:'Favorites', appShortcut:'App shortcut',
  more:'More options', advanced:'Advanced placement', location:'Location', automatic:'TV location · Automatic', fixed:'Choose a place', choosePlace:'Find a place', query:'City or street address', search:'Search', searching:'Finding places…', noPlaces:'No matching places. Try another name or enter coordinates.', lookupFailed:'Place search is unavailable. Try again or enter coordinates.', coordinates:'Exact coordinates', latitude:'Latitude', longitude:'Longitude', placeName:'Place name', label:'Label',
  hours:'Hours ahead', nextHours:'Next {hours} hours', days:'Following days', followingDays:'{days} following days', units:'Units', animation:'Animated rain clouds', millimetres:'Millimetres', inches:'Inches',
  lookahead:'Holiday lookahead (days)', holidays:'Holidays · next {days} days', flowerWeeks:'Flower work', buddhistWeeks:'Buddhist observances', THIS:'This week', NEXT:'Next week', BOTH:'This week and next week',
  source_thai:'Thailand holidays', source_flowers:'Flower work', source_buddhist:'Buddhist observances', source_spain:'Spain / Catalunya holidays', source_usa:'US federal holidays', source_china:'Mainland China holidays',
  bangkok:'Use Bangkok time', thaiNames:'Thai names', chinaWorkingDays:'China working-day exceptions', spanishNational:'Spanish national holidays', catalunya:'Catalunya', tarragona:'Tarragona', tivissa:'Tivissa',
  source:'Air-quality source', model:'Nearby model estimate', airbkk:'AirBKK station', station:'Station', trends:'24-hour + 30-day trends', sourceHelp:'Station measurements and model estimates use different sources. Both dashboard trends remain available.',
  appsCount:'{count} apps', bottomRow:'One bottom row', unnamed:'Fixed place', removeWidget:'Remove this card', removeFavorite:'Remove from Favorites', remove:'Remove', unavailable:'Unavailable app',
  drag:'Drag a grip to reorder', dragApp:'Drag {name} to reorder', rowActions:'Actions for {name}', up:'Move up', down:'Move down', first:'Move to beginning', last:'Move to end', closeActions:'Close actions',
  moved:'{name} moved to {position} of {count}', dragStart:'Moving {name}', dragCancel:'Reorder canceled', undoReorder:'Undo reorder', findApps:'Search TV apps', picked:'{count} selected', selectedApps:'Selected apps', keyboardReorder:'Use row actions, or Alt + Up/Down on a grip.',
    page:'Page {page}', pageLabel:'Page', column:'Column', row:'Row', width:'Width', height:'Height', columns:'Grid columns', rows:'Grid rows', artwork:'Favorites artwork', small:'Small icons', banner:'Banners',
  compact:'Compact', wide:'Wide', tall:'Tall', full:'Full width', size:'Size', move:'Move', resize:'Resize', left:'Move left', right:'Move right', moveUp:'Move card up', moveDown:'Move card down', smallerWidth:'Narrower', largerWidth:'Wider', smallerHeight:'Shorter', largerHeight:'Taller',
  dragCard:'Drag to move {name}', resizeCard:'Drag to resize {name}', blocked:'That position needs more room. Your layout is unchanged.', movedCard:'Card moved in your draft', resizedCard:'Card resized in your draft', noRoom:'There is no room for that card. Choose another page or make room first.',
  schematic:'Layout preview · exact content is rendered on the TV.', recommended:'Use recommended layout', recommendHelp:'Rain across the top, Calendar beside Air with both trends, Favorites across the bottom. All four on one screen.', useLayout:'Use this layout in my draft', extraCards:'Additional cards are kept on other pages.', selectCard:'Choose a card',
  gridError:'Choose a valid grid in Advanced placement.', placementError:'A card overlaps another or extends outside its page. Adjust it before updating.', rangeError:'Check the forecast or calendar range.', coordinateError:'Enter valid latitude and longitude.', invalid:'Check the highlighted fields before updating.',
  busy:'Finish the current action on {tv}, then update. Your changes are kept.',     remaining:'Editing access expires in {minutes} minutes without activity.', failed:'Could not reach {tv}. Your changes are kept.', errorHelp:'Details',   change_grid:'Dashboard grid', change_artwork:'Favorites artwork', change_add:'Add {name} on {page}', change_remove:'Remove {name}', change_placement:'{name} · size and position', change_favorites:'Favorites · order and selected apps', change_setting:'{name} · {setting}',
  on:'On', off:'Off', empty:'Your dashboard is empty. Add a widget when you want one.', renameHint:'Use a label to distinguish cards with the same location.',
  inputHours:'Forecast hours', inputDays:'Following-day count', pickAnother:'Choose another card',  },
 th:{
  touchLayoutHelp:'จัดเรียงหน้าจอแท็บเล็ต แล้วตรวจสอบและอัปเดต การเปลี่ยนแปลงจะอยู่ที่นี่จนกว่าจะอัปเดตหรือยกเลิก',touchSmall:'เล็ก',touchRegular:'ปกติ',touchWide:'กว้าง',touchUpdate:'อัปเดตแท็บเล็ต',touchDiscard:'ยกเลิกการจัดเรียง',touchConflict:'การจัดเรียงบนแท็บเล็ตเปลี่ยนไป โปรดยกเลิกฉบับร่างแล้วจัดเรียงใหม่',
  androidWidget:'วิดเจ็ตจากแอป Android',androidSetup:'เพิ่มและตั้งค่าวิดเจ็ต Android บนทีวีหรืออุปกรณ์นี้ จากหน้านี้สามารถย้าย ปรับขนาด หรือลบวิดเจ็ตที่ตั้งค่าแล้วได้',unsupportedWidget:'Homeboard เวอร์ชันนี้ไม่รองรับวิดเจ็ตนี้',
  providers:'รับผู้ให้บริการพื้นหลัง',providerFor:'ผู้ให้บริการสำหรับ {tv}',providerHelp:'ติดตั้งแอปแยก แล้วเลือกทีวีเองใน Google Play การจับคู่ไม่ได้เลือกทีวีใน Play ความพร้อมขึ้นอยู่กับบัญชีและภูมิภาค การติดตั้งไม่เปลี่ยนพื้นหลัง การมีในร้านค้าไม่ได้ยืนยันความปลอดภัยหรือความเข้ากันได้',providerInstalled:'ติดตั้งบนทีวีนี้แล้ว · {version}',providerMissing:'ยังไม่ได้ติดตั้งบนทีวีนี้',providerPlay:'เปิด Google Play',providerPublisher:'เปิดหน้าผู้เผยแพร่',providerOnTV:'บนทีวีนี้: ตั้งค่า → รูปลักษณ์ → พื้นหลัง → รับผู้ให้บริการ → ตั้งค่า / ดูตัวอย่าง แล้วเลือกใช้พื้นหลัง',

  addTVIcon:'เพิ่มทีวีไปยังหน้าจอโฮม',iconName:'ชื่อไอคอน',shortcutFor:'สร้างทางลัดสำหรับ {tv}',shortcutAndroid:'Android Chrome: เปิดเมนูเบราว์เซอร์ → เพิ่มไปยังหน้าจอหลัก → สร้างทางลัด → เพิ่ม',shortcutIPhone:'iPhone Safari: แชร์ → เพิ่มไปยังหน้าจอโฮม → เพิ่ม',shortcutReconnect:'เมื่อต้องการใช้อีกครั้ง เปิด ตั้งค่าจากโทรศัพท์ บนทีวีนี้ก่อน จากนั้นแตะไอคอนและอนุญาตการเชื่อมต่อ หากที่อยู่ทีวีเปลี่ยน ให้สแกนคิวอาร์ปัจจุบันและสร้างทางลัดใหม่',shortcutWrongTV:'ทางลัดนี้เป็นของทีวีอีกเครื่อง โปรดสแกนคิวอาร์ของทีวีปัจจุบัน',

  positionFixed:'ตำแหน่ง: แถบด้านบน · คงที่',topBar:'แถบด้านบน',fixedSlot:'ตำแหน่งคงที่',dashboard:'แดชบอร์ด',fixedHelp:'นาฬิกาโลกอยู่ข้างการตั้งค่า เปลี่ยนเมืองได้ที่นี่',
  app:'Homeboard', overview:'แดชบอร์ดของคุณ', connected:'เชื่อมต่อแล้ว', disconnected:'ตัดการเชื่อมต่อ', tv:'ทีวี', yourTV:'ทีวีของคุณ', back:'ย้อนกลับ',
  connect:'เริ่มแก้ไข', waiting:'อนุญาตการแก้ไขบน {tv}', match:'ตรวจสอบรหัส {code} บนทีวี แล้วเลือก อนุญาต',
  network:'ใช้ Wi-Fi บ้านที่เชื่อถือได้ และเปิด Homeboard ค้างไว้บนทีวี', reconnect:'เชื่อมต่อกับ {tv} อีกครั้ง', expired:'สิทธิ์แก้ไขสิ้นสุดแล้ว เปิด ตั้งค่าจากโทรศัพท์ บน {tv} แล้วเชื่อมต่อใหม่ แบบร่างของคุณยังอยู่',
  changeTV:'เชื่อมต่อทีวีอีกเครื่อง', changeTVHelp:'สิ้นสุดเซสชันนี้ แล้วสแกนคิวอาร์ของทีวีอีกเครื่อง แบบร่างจะยังผูกกับทีวีเดิม', done:'แก้ไขเสร็จแล้ว', ended:'สิ้นสุดการแก้ไขแล้ว แบบร่างเก็บไว้ในแท็บนี้', help:'ความช่วยเหลือการเชื่อมต่อ', helpText:'ใช้เครือข่ายบ้านเดียวกัน Wi-Fi สำหรับผู้เยี่ยมชมหรือการปฏิเสธเครือข่ายท้องถิ่นในเบราว์เซอร์อาจขัดขวางการเข้าถึง การเชื่อมต่อนี้ไม่เข้ารหัส',
  tap:'แตะการ์ดเพื่อเปลี่ยนการตั้งค่า', arrange:'จัดแดชบอร์ด', add:'เพิ่มวิดเจ็ต', addApps:'เพิ่มแอป', addSelected:'เพิ่มแอปที่เลือก', rain:'ฝน', calendar:'ปฏิทิน', air:'คุณภาพอากาศ', favorites:'แอปโปรด', appShortcut:'ทางลัดแอป',
  more:'ตัวเลือกเพิ่มเติม', advanced:'ตำแหน่งขั้นสูง', location:'ตำแหน่ง', automatic:'ตำแหน่งทีวี · อัตโนมัติ', fixed:'เลือกสถานที่', choosePlace:'ค้นหาสถานที่', query:'เมืองหรือที่อยู่', search:'ค้นหา', searching:'กำลังค้นหาสถานที่…', noPlaces:'ไม่พบสถานที่ ลองชื่ออื่นหรือป้อนพิกัด', lookupFailed:'ค้นหาสถานที่ไม่ได้ ลองอีกครั้งหรือป้อนพิกัด', coordinates:'พิกัดที่แน่นอน', latitude:'ละติจูด', longitude:'ลองจิจูด', placeName:'ชื่อสถานที่', label:'ป้ายชื่อ',
  hours:'ชั่วโมงล่วงหน้า', nextHours:'{hours} ชั่วโมงข้างหน้า', days:'วันถัดไป', followingDays:'{days} วันถัดไป', units:'หน่วย', animation:'ภาพเคลื่อนไหวเมฆฝน', millimetres:'มิลลิเมตร', inches:'นิ้ว',
  lookahead:'วันหยุดล่วงหน้า (วัน)', holidays:'วันหยุด · {days} วันข้างหน้า', flowerWeeks:'งานดอกไม้', buddhistWeeks:'วันพระ', THIS:'สัปดาห์นี้', NEXT:'สัปดาห์หน้า', BOTH:'สัปดาห์นี้และสัปดาห์หน้า',
  source_thai:'วันหยุดไทย', source_flowers:'งานดอกไม้', source_buddhist:'วันพระ', source_spain:'วันหยุดสเปน / กาตาลุญญา', source_usa:'วันหยุดรัฐบาลสหรัฐฯ', source_china:'วันหยุดจีนแผ่นดินใหญ่',
  bangkok:'ใช้เวลาในกรุงเทพฯ', thaiNames:'ชื่อภาษาไทย', chinaWorkingDays:'วันทำงานพิเศษของจีน', spanishNational:'วันหยุดสเปน', catalunya:'กาตาลุญญา', tarragona:'ตาร์ราโกนา', tivissa:'ติบิสซา',
  source:'แหล่งข้อมูลคุณภาพอากาศ', model:'ค่าประมาณจากแบบจำลองใกล้เคียง', airbkk:'สถานี AirBKK', station:'สถานี', trends:'แนวโน้ม 24 ชั่วโมง + 30 วัน', sourceHelp:'ค่าจากสถานีและแบบจำลองใช้แหล่งข้อมูลต่างกัน แนวโน้มทั้งสองยังแสดงบนแดชบอร์ด',
  appsCount:'{count} แอป', bottomRow:'หนึ่งแถวด้านล่าง', unnamed:'สถานที่คงที่', removeWidget:'นำการ์ดนี้ออก', removeFavorite:'นำออกจากแอปโปรด', remove:'นำออก', unavailable:'แอปไม่พร้อมใช้งาน',
  drag:'ลากที่จับเพื่อเรียงลำดับ', dragApp:'ลาก {name} เพื่อเรียงลำดับ', rowActions:'การทำงานสำหรับ {name}', up:'เลื่อนขึ้น', down:'เลื่อนลง', first:'ย้ายไปต้นรายการ', last:'ย้ายไปท้ายรายการ', closeActions:'ปิดการทำงาน',
  moved:'ย้าย {name} ไปตำแหน่ง {position} จาก {count}', dragStart:'กำลังย้าย {name}', dragCancel:'ยกเลิกการเรียงลำดับ', undoReorder:'เลิกทำการเรียงลำดับ', findApps:'ค้นหาแอปบนทีวี', picked:'เลือก {count} แอป', selectedApps:'แอปที่เลือก', keyboardReorder:'ใช้เมนูแต่ละรายการ หรือ Alt + ขึ้น/ลง บนที่จับ',
    page:'หน้า {page}', pageLabel:'หน้า', column:'คอลัมน์', row:'แถว', width:'ความกว้าง', height:'ความสูง', columns:'คอลัมน์ตาราง', rows:'แถวตาราง', artwork:'รูปแบบแอปโปรด', small:'ไอคอนเล็ก', banner:'แบนเนอร์',
  compact:'กะทัดรัด', wide:'กว้าง', tall:'สูง', full:'เต็มความกว้าง', size:'ขนาด', move:'ย้าย', resize:'ปรับขนาด', left:'ย้ายซ้าย', right:'ย้ายขวา', moveUp:'ย้ายการ์ดขึ้น', moveDown:'ย้ายการ์ดลง', smallerWidth:'แคบลง', largerWidth:'กว้างขึ้น', smallerHeight:'เตี้ยลง', largerHeight:'สูงขึ้น',
  dragCard:'ลากเพื่อย้าย {name}', resizeCard:'ลากเพื่อปรับขนาด {name}', blocked:'ตำแหน่งนั้นมีพื้นที่ไม่พอ เค้าโครงของคุณไม่เปลี่ยน', movedCard:'ย้ายการ์ดในแบบร่างแล้ว', resizedCard:'ปรับขนาดการ์ดในแบบร่างแล้ว', noRoom:'ไม่มีพื้นที่สำหรับการ์ดนั้น เลือกหน้าอื่นหรือเพิ่มพื้นที่ก่อน',
  schematic:'ตัวอย่างเค้าโครง · ทีวีแสดงเนื้อหาจริง', recommended:'ใช้เค้าโครงแนะนำ', recommendHelp:'ฝนด้านบน ปฏิทินข้างคุณภาพอากาศพร้อมแนวโน้มทั้งสอง แอปโปรดด้านล่าง ทั้งสี่อยู่หน้าเดียวกัน', useLayout:'ใช้เค้าโครงนี้ในแบบร่าง', extraCards:'เก็บการ์ดเพิ่มเติมไว้ในหน้าอื่น', selectCard:'เลือกการ์ด',
  gridError:'เลือกตารางที่ถูกต้องในตำแหน่งขั้นสูง', placementError:'การ์ดทับกันหรืออยู่นอกหน้า ปรับก่อนอัปเดต', rangeError:'ตรวจสอบช่วงพยากรณ์หรือปฏิทิน', coordinateError:'ป้อนละติจูดและลองจิจูดที่ถูกต้อง', invalid:'ตรวจสอบช่องที่เน้นก่อนอัปเดต',
  busy:'ทำรายการบน {tv} ให้เสร็จก่อน แล้วอัปเดต แบบร่างยังอยู่',     remaining:'สิทธิ์แก้ไขจะหมดใน {minutes} นาทีหากไม่ใช้งาน', failed:'เชื่อมต่อ {tv} ไม่ได้ แบบร่างของคุณยังอยู่', errorHelp:'รายละเอียด',   change_grid:'ตารางแดชบอร์ด', change_artwork:'รูปแบบแอปโปรด', change_add:'เพิ่ม {name} บน {page}', change_remove:'นำ {name} ออก', change_placement:'{name} · ขนาดและตำแหน่ง', change_favorites:'แอปโปรด · ลำดับและแอปที่เลือก', change_setting:'{name} · {setting}',
  on:'เปิด', off:'ปิด', empty:'แดชบอร์ดว่าง เพิ่มวิดเจ็ตเมื่อต้องการ', renameHint:'ใช้ป้ายชื่อเพื่อแยกการ์ดที่มีตำแหน่งเดียวกัน',
  inputHours:'ชั่วโมงพยากรณ์', inputDays:'จำนวนวันถัดไป', pickAnother:'เลือกการ์ดอื่น',  }
};

Object.assign(window.PhoneStrings.en, {
  "grocery": "Groceries",
  "gCount": "{count} items",
  "gChooseList": "Choose list",
  "gUnavailable": "List unavailable",
  "gListSettings": "List settings",
  "gListTitle": "List title",
  "gNewList": "New list name",
  "gCreateList": "Create list",
  "gDeleteList": "Delete list",
  "gDeleteListConfirm": "Delete this list and its saved products? Its widgets will show another list. Update TV saves this change.",
  "gList": "Shopping list",
  "gStaples": "Staples",
  "gProducts": "Products",
  "gDraftHelp": "Phone draft · Add items here, then Update TV. Return the TV to Home first.",
  "gQuickAdd": "Add an item…",
  "gDuplicate": "Already on the list",
  "gEditExisting": "Edit existing item",
  "gAddAnother": "Add another anyway",
  "gAdd": "Add",
  "gAddSeveral": "Add several",
  "gOnePerLine": "One item per line",
  "gPreviewBatch": "Preview items",
  "gAddBatch": "Add these items to draft",
  "gDrag": "Reorder {name}",
  "gMoved": "Item order updated",
  "gMoveUp": "Move {name} up",
  "gMoveDown": "Move {name} down",
  "gEmpty": "No groceries listed. Add your first item above.",
  "gNewProduct": "New product",
  "gNoStaples": "Save regularly bought products as staples to add them again.",
  "gStock": "Reported stock",
  "gUnknown": "Unknown",
  "gReported": "Reported",
  "gState_unknown": "Stock unknown",
  "gState_enough": "Enough",
  "gState_need": "Need more",
  "gNotTracked": "Stock not tracked yet",
  "gSuggest": "Suggested: {amount} {unit}",
  "gReason": "Deficit {deficit} {unit}; expected stock after purchase {expected} {unit}.",
  "gReviewExisting": "Review existing list quantity",
  "gAddToList": "Add to shopping list",
  "gEditProduct": "Edit product / stock",
  "gUndoDraft": "Undo last grocery draft change",
  "gItemDetails": "Item details",
  "gName": "Item name",
  "gProduct": "Product",
  "gFreeText": "Free text · No product link",
  "gQuantityText": "Quantity text",
  "gNote": "Note",
  "gKeepStaple": "Keep as staple",
  "gStructured": "Use confirmed amount and unit",
  "gAmount": "Amount",
  "gUnit": "Unit",
  "gSaveItem": "Save item to draft",
  "gAlreadyProduct": "This product already has a shopping need. Edit it or confirm an increase.",
  "gIncrease": "Confirm total: {amount} {unit}",
  "gRemove": "Remove from list",
  "gCancel": "Cancel",
  "gProductDetails": "Product details",
  "gBrand": "Brand",
  "gVariant": "Variant",
  "gAliases": "Other names / aliases",
  "gCategory": "Category",
  "gUnits": "Units and packaging",
  "gBaseUnit": "Stock base unit",
  "gPieces": "Pieces",
  "gPackageName": "Package unit name (e.g. carton)",
  "gPackageSize": "One package contains (in base units)",
  "gUnitHelp": "Supported units: g / kg, ml / l, piece / dozen, or this product’s confirmed package name. A carton has no universal size.",
  "gUsualAmount": "Usual purchase amount",
  "gUsualUnit": "Usual purchase unit",
  "gStockPolicy": "Staple stock policy",
  "gTracking": "Stock tracking",
  "gManual": "Manual need",
  "gTrackQuantity": "Track quantity",
  "gState": "Stock state",
  "gThreshold": "Low at or below",
  "gTarget": "Desired stock target",
  "gIncrement": "Loose-goods purchase increment",
  "gStockHelp": "Leave stock blank if unknown. Target must exceed threshold. Stock never decreases automatically. A stock change does not clear shopping items.",
  "gSaveProduct": "Save product to draft",
  "gDeleteProduct": "Delete saved product",
  "gDeleteProductConfirm": "Delete this reusable product? Current shopping rows stay as free text.",
  "gMerge": "Merge products",
  "gMergeInto": "Merge into product",
  "gChooseProduct": "Choose a product",
  "gPreviewMerge": "Preview merge",
  "gMergeWarning": "Merge {source} into {target}. Keep the target product’s package and stock report; the source report is discarded. Both current needs will combine only with compatible confirmed units.",
  "gConfirmMerge": "Confirm merge into draft",
  "gInvalid": "Check names, limits and decimal quantities (up to 6 decimal places). Stock needs a unit, timestamp, threshold and target; target must exceed threshold. Maximum 200 items/products per list.",
  "gIncompatible": "Units are unknown or incompatible. Confirm the product’s base unit and package size, or keep free text.",
  "gChanged": "Update groceries: {name}"
});
Object.assign(window.PhoneStrings.th, {
  "grocery": "ของชำ",
  "gCount": "{count} รายการ",
  "gChooseList": "เลือกรายการ",
  "gUnavailable": "ไม่สามารถเปิดรายการได้",
  "gListSettings": "ตั้งค่ารายการ",
  "gListTitle": "ชื่อรายการ",
  "gNewList": "ชื่อรายการใหม่",
  "gCreateList": "สร้างรายการ",
  "gDeleteList": "ลบรายการ",
  "gDeleteListConfirm": "ลบรายการและสินค้าที่บันทึกไว้? วิดเจ็ตจะแสดงรายการอื่น กดอัปเดตทีวีเพื่อบันทึก",
  "gList": "รายการซื้อของ",
  "gStaples": "ของที่ซื้อประจำ",
  "gProducts": "สินค้า",
  "gDraftHelp": "ฉบับร่างในโทรศัพท์ · เพิ่มแล้วกดอัปเดตทีวี กลับหน้าหลักทีวีก่อน",
  "gQuickAdd": "เพิ่มสินค้า…",
  "gDuplicate": "มีในรายการแล้ว",
  "gEditExisting": "แก้ไขรายการเดิม",
  "gAddAnother": "เพิ่มอีกหนึ่งรายการ",
  "gAdd": "เพิ่ม",
  "gAddSeveral": "เพิ่มหลายรายการ",
  "gOnePerLine": "หนึ่งสินค้าต่อบรรทัด",
  "gPreviewBatch": "ดูตัวอย่างรายการ",
  "gAddBatch": "เพิ่มรายการเหล่านี้ในฉบับร่าง",
  "gDrag": "เรียงลำดับ {name}",
  "gMoved": "อัปเดตลำดับแล้ว",
  "gMoveUp": "เลื่อน {name} ขึ้น",
  "gMoveDown": "เลื่อน {name} ลง",
  "gEmpty": "ยังไม่มีรายการ เพิ่มสินค้าด้านบน",
  "gNewProduct": "สินค้าใหม่",
  "gNoStaples": "บันทึกสินค้าที่ซื้อบ่อยไว้เพื่อเพิ่มอีกครั้ง",
  "gStock": "สต็อกที่รายงาน",
  "gUnknown": "ไม่ทราบ",
  "gReported": "รายงานเมื่อ",
  "gState_unknown": "ไม่ทราบสต็อก",
  "gState_enough": "มีพอ",
  "gState_need": "ต้องซื้อเพิ่ม",
  "gNotTracked": "ยังไม่ติดตามสต็อก",
  "gSuggest": "แนะนำ: {amount} {unit}",
  "gReason": "ขาด {deficit} {unit}; หลังซื้อจะมี {expected} {unit}",
  "gReviewExisting": "ตรวจสอบจำนวนในรายการเดิม",
  "gAddToList": "เพิ่มในรายการซื้อของ",
  "gEditProduct": "แก้ไขสินค้า / สต็อก",
  "gUndoDraft": "เลิกทำการแก้ไขรายการของชำล่าสุด",
  "gItemDetails": "รายละเอียดรายการ",
  "gName": "ชื่อสินค้า",
  "gProduct": "สินค้า",
  "gFreeText": "ข้อความอิสระ · ไม่เชื่อมสินค้า",
  "gQuantityText": "ข้อความจำนวน",
  "gNote": "หมายเหตุ",
  "gKeepStaple": "เก็บเป็นของที่ซื้อประจำ",
  "gStructured": "ใช้จำนวนและหน่วยที่ยืนยันแล้ว",
  "gAmount": "จำนวน",
  "gUnit": "หน่วย",
  "gSaveItem": "บันทึกรายการในฉบับร่าง",
  "gAlreadyProduct": "สินค้านี้มีในรายการแล้ว แก้ไขหรือยืนยันการเพิ่มจำนวน",
  "gIncrease": "ยืนยันยอดรวม: {amount} {unit}",
  "gRemove": "นำออกจากรายการ",
  "gCancel": "ยกเลิก",
  "gProductDetails": "รายละเอียดสินค้า",
  "gBrand": "ยี่ห้อ",
  "gVariant": "ชนิดสินค้า",
  "gAliases": "ชื่ออื่น",
  "gCategory": "หมวดหมู่",
  "gUnits": "หน่วยและบรรจุภัณฑ์",
  "gBaseUnit": "หน่วยฐานของสต็อก",
  "gPieces": "ชิ้น",
  "gPackageName": "ชื่อหน่วยบรรจุ (เช่น carton)",
  "gPackageSize": "ปริมาณต่อหนึ่งบรรจุ (หน่วยฐาน)",
  "gUnitHelp": "หน่วยที่รองรับ: g / kg, ml / l, piece / dozen หรือชื่อบรรจุที่ยืนยันแล้ว ขนาดกล่องขึ้นอยู่กับสินค้า",
  "gUsualAmount": "จำนวนที่ซื้อประจำ",
  "gUsualUnit": "หน่วยที่ซื้อประจำ",
  "gStockPolicy": "นโยบายสต็อกของที่ซื้อประจำ",
  "gTracking": "การติดตามสต็อก",
  "gManual": "ระบุความต้องการเอง",
  "gTrackQuantity": "ติดตามจำนวน",
  "gState": "สถานะสต็อก",
  "gThreshold": "ต่ำเมื่อเท่ากับหรือน้อยกว่า",
  "gTarget": "สต็อกเป้าหมาย",
  "gIncrement": "จำนวนขั้นต่ำต่อการซื้อแบบแบ่งขาย",
  "gStockHelp": "เว้นว่างหากไม่ทราบ เป้าหมายต้องมากกว่าเกณฑ์ สต็อกไม่ลดเอง การแก้ไขสต็อกไม่ลบรายการซื้อของ",
  "gSaveProduct": "บันทึกสินค้าในฉบับร่าง",
  "gDeleteProduct": "ลบสินค้าที่บันทึก",
  "gDeleteProductConfirm": "ลบสินค้าที่ใช้ซ้ำ? รายการซื้อของปัจจุบันจะคงเป็นข้อความอิสระ",
  "gMerge": "รวมสินค้า",
  "gMergeInto": "รวมเข้ากับสินค้า",
  "gChooseProduct": "เลือกสินค้า",
  "gPreviewMerge": "ดูตัวอย่างการรวม",
  "gMergeWarning": "รวม {source} เข้ากับ {target} ใช้ขนาดบรรจุและสต็อกของสินค้าเป้าหมาย ละทิ้งรายงานเดิม รวมรายการได้เมื่อหน่วยที่ยืนยันเข้ากัน",
  "gConfirmMerge": "ยืนยันรวมในฉบับร่าง",
  "gInvalid": "ตรวจสอบชื่อ ขีดจำกัด และทศนิยมไม่เกิน 6 ตำแหน่ง สต็อกต้องมีหน่วย เวลา เกณฑ์และเป้าหมาย เป้าหมายต้องมากกว่าเกณฑ์ ไม่เกิน 200 รายการ/สินค้าต่อรายการ",
  "gIncompatible": "หน่วยไม่ทราบหรือไม่เข้ากัน ยืนยันหน่วยฐานและขนาดบรรจุ หรือใช้ข้อความอิสระ",
  "gChanged": "อัปเดตรายการของชำ: {name}"
});

window.PhoneStrings.en.gPackageChange="This changes the meaning of listed package quantities. Review all linked shopping items before Update TV. Continue?";
window.PhoneStrings.th.gPackageChange="การเปลี่ยนนี้มีผลต่อจำนวนบรรจุในรายการ ตรวจสอบรายการที่เชื่อมก่อนอัปเดตทีวี ดำเนินการต่อ?";

window.PhoneStrings.en.gUseSuggestion="Use suggested: {amount} {unit}";
window.PhoneStrings.th.gUseSuggestion="ใช้จำนวนที่แนะนำ: {amount} {unit}";


Object.assign(window.PhoneStrings.en, {
  "gCheckStaples": "Check staples",
  "gFilter": "Show staples",
  "gAllStaples": "All staples",
  "gNoMatches": "No staples in this view. Choose All staples to see the rest.",
  "gRowOptions": "Options for {name}",
  "gResumeEdit": "Continue editing {name}",
  "gListed": "Already on list · Tap the item to change its quantity.",
  "gAdded": "Added {name} · Not on TV yet",
  "gStockReason": "Low at {low} · Target {target} · Would leave {expected} after purchase.",
  "gPackageMeaning": "1 {unit} contains {amount}. Round up to whole packages.",
  "gNameRequired": "Enter an item name.",
  "gDecimalRequired": "Enter a non-negative decimal, up to 6 decimal places; purchase amounts must be above zero.",
  "gPackageRequired": "Enter a package name and choose what it contains (volume, weight or pieces).",
  "gUnitRequired": "Choose a unit for the reported stock.",
  "gTargetRequired": "Desired stock must be above the low-stock point.",
  "gPackageReview": "Review the changed package and its listed quantities in item details before updating TV.",
  "gMeasureUnit": "Measure in",
  "gOutcomeAdded": "Add {name}",
  "gOutcomeEdited": "Change {name}",
  "gOutcomeRemoved": "Remove {name}",
  "gOutcomeKept": "Keep {name} for reuse",
  "gOutcomeProduct": "Update product: {name}",
  "gOutcomeForgot": "Forget saved product: {name}",
  "gListDetailsChanged": "Change list name or item order",
  "gKeepStaple": "Keep for next time",
  "gManual": "Simple status",
  "gTrackQuantity": "Measured amount",
  "gState_unknown": "Not sure",
  "gPackageSize": "One package contains",
  "gReviewExisting": "Already on list · Change quantity",
  });

Object.assign(window.PhoneStrings.th, {
  "gCheckStaples": "ตรวจของที่ซื้อประจำ",
  "gFilter": "แสดงของที่ซื้อประจำ",
  "gAllStaples": "ทั้งหมด",
  "gNoMatches": "ไม่มีสินค้าในมุมมองนี้ เลือกทั้งหมดเพื่อดูสินค้าอื่น",
  "gRowOptions": "ตัวเลือกสำหรับ {name}",
  "gResumeEdit": "แก้ไข {name} ต่อ",
  "gListed": "มีในรายการแล้ว · แตะสินค้าเพื่อแก้จำนวน",
  "gAdded": "เพิ่ม {name} แล้ว · ยังไม่ได้อัปเดตทีวี",
  "gStockReason": "เกณฑ์ต่ำ {low} · เป้าหมาย {target} · หลังซื้อจะมี {expected}",
  "gPackageMeaning": "1 {unit} มี {amount} ปัดขึ้นเป็นบรรจุเต็ม",
  "gNameRequired": "กรอกชื่อสินค้า",
  "gDecimalRequired": "กรอกทศนิยมที่ไม่ติดลบ ไม่เกิน 6 ตำแหน่ง จำนวนซื้อต้องมากกว่าศูนย์",
  "gPackageRequired": "กรอกชื่อบรรจุและเลือกหน่วยปริมาตร น้ำหนัก หรือชิ้น",
  "gUnitRequired": "เลือกหน่วยของสต็อกที่รายงาน",
  "gTargetRequired": "สต็อกเป้าหมายต้องมากกว่าเกณฑ์ต่ำ",
  "gPackageReview": "ตรวจขนาดบรรจุที่เปลี่ยนและจำนวนในรายการก่อนอัปเดตทีวี",
  "gMeasureUnit": "หน่วยที่ใช้วัด",
  "gOutcomeAdded": "เพิ่ม {name}",
  "gOutcomeEdited": "แก้ไข {name}",
  "gOutcomeRemoved": "นำ {name} ออก",
  "gOutcomeKept": "เก็บ {name} เพื่อใช้ซ้ำ",
  "gOutcomeProduct": "อัปเดตสินค้า: {name}",
  "gOutcomeForgot": "ลบสินค้าที่บันทึก: {name}",
  "gListDetailsChanged": "เปลี่ยนชื่อหรือลำดับรายการ",
  "gKeepStaple": "เก็บไว้ซื้อครั้งต่อไป",
  "gManual": "สถานะอย่างง่าย",
  "gTrackQuantity": "ปริมาณที่วัด",
  "gState_unknown": "ไม่แน่ใจ",
  "gPackageSize": "ปริมาณต่อหนึ่งบรรจุ",
  "gReviewExisting": "มีในรายการแล้ว · แก้จำนวน",
  });

window.PhoneStrings.en.gDone='Done';
window.PhoneStrings.th.gDone='เสร็จ';

window.PhoneStrings.en.gFinishEdit='Finish or cancel the unfinished item before changing lists.';
window.PhoneStrings.th.gFinishEdit='แก้ไขสินค้าให้เสร็จหรือยกเลิกก่อนเปลี่ยนรายการ';

window.PhoneStrings.en.gOutcomeCount='{count} item/product changes';
window.PhoneStrings.th.gOutcomeCount='เปลี่ยนแปลง {count} รายการ/สินค้า';

window.PhoneStrings.en.gUnfinished='An item edit needs attention';
window.PhoneStrings.th.gUnfinished='มีสินค้าที่ยังแก้ไขไม่เสร็จ';

Object.assign(window.PhoneStrings.en, {"gHowMuch": "How much?", "gCustomText": "Use custom text", "gChooseAmount": "Choose amount and unit", "gUsualPurchase": "Usual purchase", "gStockPolicy": "Track stock", "gOnList": "On list: {amount}", "gAddAmount": "Add {amount} {unit}", "gChangeAmount": "Change {before} → {after}"});

Object.assign(window.PhoneStrings.th, {"gHowMuch": "จำนวนเท่าไร?", "gCustomText": "ใช้ข้อความอิสระ", "gChooseAmount": "เลือกจำนวนและหน่วย", "gUsualPurchase": "จำนวนที่ซื้อประจำ", "gStockPolicy": "ติดตามสต็อก", "gOnList": "ในรายการ: {amount}", "gAddAmount": "เพิ่ม {amount} {unit}", "gChangeAmount": "เปลี่ยน {before} → {after}"});

Object.assign(window.PhoneStrings.en, {"gRecoveredEdit": "Unfinished grocery edit: {name}", "gRecoveredHelp": "Its widget or list changed on the TV. Finish or cancel this edit here; keeping the edit does not add a dashboard widget.", "gRestoreDraftList": "Restore list in my draft to keep this edit"});

Object.assign(window.PhoneStrings.th, {"gRecoveredEdit": "การแก้ไขที่ยังไม่เสร็จ: {name}", "gRecoveredHelp": "วิดเจ็ตหรือรายการเปลี่ยนบนทีวี แก้ไขต่อหรือยกเลิกที่นี่ การเก็บฉบับร่างไม่เพิ่มวิดเจ็ตบนแดชบอร์ด", "gRestoreDraftList": "คืนรายการในฉบับร่างเพื่อเก็บการแก้ไขนี้"});

Object.assign(window.PhoneStrings.en,{"timer": "Timers & alarms", "timerLive": "Actions happen immediately on this TV. Layout Undo does not rewind timers.", "timerSound": "Alerts sound even while another app is open. TV must be on and audible.", "timerZone": "TV timezone: {zone}", "timerPermission": "Allow Alarms & reminders on the TV using Configure in the full-screen Timers widget.", "timerAudioError": "The last alert could not play. Check TV audio and permissions.", "timerEmpty": "No timers or event alarms yet.", "timerCooking": "Cooking timer", "timerEvent": "Event alarm", "timerPause": "Pause", "timerResume": "Resume", "timerAdd": "+1 minute", "timerRestart": "Restart", "timerStop": "Stop", "timerSilence": "Stop alert sound", "timerNew": "New timer or alarm", "timerPreset": "{minutes} min", "timerName": "Name (optional)", "timerKind": "Timer or event alarm", "timerMinutes": "Minutes", "timerSeconds": "Seconds", "timerLocal": "Event date and time (TV timezone)", "timerDateHelp": "Use a future date and time. This alarm is once only. Dates are entered as CE (ISO).", "timerStart": "Start timer", "timerSet": "Set alarm", "timerOriginal": "Original duration: {time}", "timerPending": "A timer action has no confirmed result. Retry it before sending another action; it will not be applied twice.", "timerRetry": "Retry timer action", "timerInvalid": "Enter minutes and seconds within range.", "timerDisconnected": "Connection lost. Existing timers continue on the TV.", "timerState_running": "Running", "timerState_paused": "Paused", "timerState_done": "Done — needs attention", "timerState_stopped": "Stopped", "timerState_interrupted": "Interrupted by TV restart — restart when ready", "timerState_missed": "Missed while TV was off"});
Object.assign(window.PhoneStrings.th,{"timer": "ตัวจับเวลาและนาฬิกาปลุก", "timerLive": "คำสั่งมีผลทันทีบนทีวี การเลิกทำผังไม่ย้อนเวลาจับเวลา", "timerSound": "มีเสียงปลุกแม้เปิดแอปอื่น ทีวีต้องเปิดและไม่ปิดเสียง", "timerZone": "เขตเวลาทีวี: {zone}", "timerPermission": "โปรดอนุญาตนาฬิกาปลุกและการช่วยเตือนบนทีวี ผ่านตั้งค่าในหน้าตัวจับเวลาเต็มจอ", "timerAudioError": "เสียงปลุกล่าสุดเล่นไม่ได้ โปรดตรวจเสียงทีวีและสิทธิ์", "timerEmpty": "ยังไม่มีตัวจับเวลาหรือนาฬิกาปลุก", "timerCooking": "จับเวลาทำอาหาร", "timerEvent": "ปลุกตามวันและเวลา", "timerPause": "หยุดชั่วคราว", "timerResume": "ทำต่อ", "timerAdd": "+1 นาที", "timerRestart": "เริ่มใหม่", "timerStop": "หยุด", "timerSilence": "หยุดเสียงปลุก", "timerNew": "ตั้งเวลาหรือปลุกใหม่", "timerPreset": "{minutes} นาที", "timerName": "ชื่อ (ไม่บังคับ)", "timerKind": "จับเวลาหรือปลุกตามวันและเวลา", "timerMinutes": "นาที", "timerSeconds": "วินาที", "timerLocal": "วันที่และเวลาปลุก (เขตเวลาทีวี)", "timerDateHelp": "เลือกวันและเวลาในอนาคต ปลุกครั้งเดียว กรอกวันที่เป็น ค.ศ. (ISO)", "timerStart": "เริ่มจับเวลา", "timerSet": "ตั้งปลุก", "timerOriginal": "ระยะเวลาเดิม: {time}", "timerPending": "ยังไม่ทราบผลคำสั่ง โปรดลองคำสั่งเดิมอีกครั้งก่อนส่งคำสั่งใหม่ ระบบจะไม่ทำซ้ำ", "timerRetry": "ลองคำสั่งอีกครั้ง", "timerInvalid": "โปรดกรอกนาทีและวินาทีในช่วงที่กำหนด", "timerDisconnected": "ขาดการเชื่อมต่อ ตัวจับเวลาบนทีวียังทำงานต่อ", "timerState_running": "กำลังทำงาน", "timerState_paused": "หยุดชั่วคราว", "timerState_done": "ครบเวลา — โปรดตรวจดู", "timerState_stopped": "หยุดแล้ว", "timerState_interrupted": "ทีวีเริ่มใหม่ — เริ่มจับเวลาใหม่เมื่อพร้อม", "timerState_missed": "พลาดการปลุกระหว่างทีวีปิด"});

Object.assign(window.PhoneStrings.en,{trello:"Trello board",trelloSetupHint:"On the TV, hold OK on this widget and choose Configure to connect your board from your phone."});
Object.assign(window.PhoneStrings.th,{trello:"บอร์ด Trello",trelloSetupHint:"บนทีวี กด OK ค้างที่วิดเจ็ตนี้แล้วเลือกตั้งค่าเพื่อเชื่อมต่อบอร์ดจากโทรศัพท์"});

Object.assign(window.PhoneStrings.en,{podcast:'Podcasts'});
Object.assign(window.PhoneStrings.th,{podcast:'พอดแคสต์'});

Object.assign(window.PhoneStrings.en,{"pcTarget": "Podcasts on {tv}", "pcImmediate": "Subscriptions change immediately on this device. Layout Apply/Undo does not change subscriptions.", "pcLoading": "Loading…", "pcError": "Could not load. Keep your input and retry.", "pcCount": "{count} episodes", "pcSubscribe": "Subscribe on {tv}", "pcSubscribed": "Subscribed to {title} on {tv}", "pcQuery": "Podcast name or topic", "pcProvider": "Search via Apple Podcasts. Your query is sent to Apple.", "pcNoResults": "No shows found. Try another name or paste a feed address.", "pcPreview": "Preview feed", "pcCatalog": "View on Apple Podcasts", "pcSearch": "Search", "pcAddress": "Public HTTPS feed address"});

Object.assign(window.PhoneStrings.th,{"pcTarget": "พอดแคสต์บน {tv}", "pcImmediate": "การสมัครมีผลทันทีบนอุปกรณ์นี้ การใช้หรือเลิกทำผังไม่เปลี่ยนการสมัคร", "pcLoading": "กำลังโหลด…", "pcError": "โหลดไม่ได้ โปรดลองอีกครั้งโดยใช้ข้อมูลเดิม", "pcCount": "{count} ตอน", "pcSubscribe": "สมัครบน {tv}", "pcSubscribed": "สมัคร {title} บน {tv} แล้ว", "pcQuery": "ชื่อพอดแคสต์หรือหัวข้อ", "pcProvider": "ค้นหาผ่าน Apple Podcasts คำค้นของคุณจะถูกส่งไปยัง Apple", "pcNoResults": "ไม่พบรายการ ลองชื่ออื่นหรือวางที่อยู่ฟีด", "pcPreview": "ดูตัวอย่างฟีด", "pcCatalog": "ดูบน Apple Podcasts", "pcSearch": "ค้นหา", "pcAddress": "ที่อยู่ฟีด HTTPS สาธารณะ"});

Object.assign(window.PhoneStrings.en,{pcCancel:'Cancel'});
Object.assign(window.PhoneStrings.th,{pcCancel:'ยกเลิก'});

Object.assign(window.PhoneStrings.en,{pcDiscover:'Discover',pcFeed:'Feed address'});
Object.assign(window.PhoneStrings.th,{pcDiscover:'ค้นพบ',pcFeed:'ที่อยู่ฟีด'});

Object.assign(window.PhoneStrings.en,{"notice": "Household noticeboard", "nAppearance": "Widget appearance", "nIcon": "Header icon", "nIcon_auto": "Automatic", "nIcon_none": "None", "nIcon_pin": "Pin", "nIcon_home": "House", "nIcon_cup": "Mug", "nIcon_star": "Star", "nIcon_list": "List", "nInheritColor": "Use dashboard color", "nInheritOpacity": "Use dashboard opacity", "nColor": "Background color · #RRGGBB", "nOpacity": "Background opacity", "nDefaults": "Use defaults", "nProviderLimit": "Provider content controls its own colors", "nBoards": "Choose noticeboard", "nNewBoard": "New noticeboard", "nLocal": "Local messages · no account needed", "nBoardName": "Noticeboard name", "nAdd": "Add message", "nArchived": "Archived messages", "nMessage": "Message", "nPinned": "Pinned", "nArchive": "Archive", "nRestore": "Restore message", "nTrelloView": "Trello display", "nAllLists": "All lists", "nListMissing": "Selected list unavailable · choose a list in Configure", "nMessages": "{count} messages", "nAppearanceDraft": "Appearance is part of this draft. Review changes before Update TV; Discard restores the saved appearance."});

Object.assign(window.PhoneStrings.th,{"notice": "กระดานข้อความในบ้าน", "nAppearance": "ลักษณะวิดเจ็ต", "nIcon": "ไอคอนหัวข้อ", "nIcon_auto": "อัตโนมัติ", "nIcon_none": "ไม่มี", "nIcon_pin": "หมุด", "nIcon_home": "บ้าน", "nIcon_cup": "แก้ว", "nIcon_star": "ดาว", "nIcon_list": "รายการ", "nInheritColor": "ใช้สีแดชบอร์ด", "nInheritOpacity": "ใช้ความทึบของแดชบอร์ด", "nColor": "สีพื้นหลัง · #RRGGBB", "nOpacity": "ความทึบของพื้นหลัง", "nDefaults": "ใช้ค่าเริ่มต้น", "nProviderLimit": "เนื้อหาของผู้ให้บริการกำหนดสีของตนเอง", "nBoards": "เลือกกระดานข้อความ", "nNewBoard": "กระดานข้อความใหม่", "nLocal": "ข้อความในเครื่อง · ไม่ต้องมีบัญชี", "nBoardName": "ชื่อกระดานข้อความ", "nAdd": "เพิ่มข้อความ", "nArchived": "ข้อความที่เก็บถาวร", "nMessage": "ข้อความ", "nPinned": "ปักหมุด", "nArchive": "เก็บถาวร", "nRestore": "คืนค่าข้อความ", "nTrelloView": "การแสดง Trello", "nAllLists": "ทุกรายการ", "nListMissing": "รายการที่เลือกไม่พร้อมใช้งาน · เลือกรายการในการตั้งค่า", "nMessages": "{count} ข้อความ", "nAppearanceDraft": "ลักษณะเป็นส่วนหนึ่งของแบบร่าง ตรวจสอบก่อนอัปเดตทีวี ยกเลิกเพื่อคืนค่าลักษณะที่บันทึกไว้"});

Object.assign(window.PhoneStrings.en,{scope:'Oscilloscope',scopeTime:'Time window',scopeGain:'Display gain',millis:'Time window (ms)',gain:'Display gain',scopeSource:'Choose the shared audio source on the dashboard device. This editor cannot grant playback capture permission.'});
Object.assign(window.PhoneStrings.th,{scope:'ออสซิลโลสโคป',scopeTime:'ช่วงเวลา',scopeGain:'อัตราขยายภาพ',millis:'ช่วงเวลา (มิลลิวินาที)',gain:'อัตราขยายภาพ',scopeSource:'เลือกแหล่งเสียงร่วมบนอุปกรณ์แดชบอร์ด ตัวแก้ไขนี้ไม่สามารถให้สิทธิ์จับเสียงได้'});

Object.assign(window.PhoneStrings.en,{spectrum:'Spectrum analyzer'});
Object.assign(window.PhoneStrings.th,{spectrum:'เครื่องวิเคราะห์สเปกตรัม'});

Object.assign(window.PhoneStrings.en,{temperature:'Temperature & humidity',temperatureUv:'Show daily maximum UV'});
Object.assign(window.PhoneStrings.th,{temperature:'อุณหภูมิและความชื้น',temperatureUv:'แสดงยูวีสูงสุดรายวัน'});

// Play on the TV (videos.js, docs/plans/2026-12-11-play-from-phone.md).
Object.assign(window.PhoneStrings.en,{pvNowPlaying:'Playing on {tv}',pvNowPaused:'Paused on {tv}',pvPause:'Pause',pvPlay:'Play',pvStopTv:'Stop on the TV',pvTime:'{at} of {length}',pvLinkStarted:'Playing on {tv}. Send another link or video whenever you like.',pvSentKept:'Sent {name}. The TV keeps it for 24 hours so you can carry on later.',pvDisconnected:'Disconnected from {tv}. The TV ends the connection when Homeboard leaves its screen or after 15 minutes without use from this phone. Open Configure from phone on the TV to reconnect.',pvTitle:'Play on the TV',pvLinkTitle:'Play a link',pvLinkField:'Video address',pvLinkHint:'A direct link to a video file or stream: http, https, rtsp or ftp.',pvLinkPlay:'Play link',
 pvFileTitle:'Send a video from this phone',pvFits:'Up to {size} fits on this TV right now. The file is copied to the TV, then plays.',pvFitsUnknown:'The file is copied to the TV, then plays.',pvChoose:'Choose a video',pvChooseAnother:'Choose another',pvChooseOther:'Choose another video',
 pvFitsOk:'✓ Fits on the TV ({size} free)',pvTooBig:'This video is {size}. {tv} has room for {free} right now, so it can’t be copied there.',pvSendPlay:'Send and play',
 pvKeepOpen:'Keep this page open until the video is on the TV. If the phone sleeps, sending pauses and you can continue.',pvSending:'Sending to {tv}',pvProgress:'{sent} of {size} · {rate}/s · about {left} left',
 pvPlaysWhenArrived:'It plays on the TV as soon as it has arrived.',pvCancel:'Cancel',pvPausedTitle:'Sending paused',pvPaused:'Lost touch with the TV at {percent}%. Nothing is lost.',pvPausedWhy:'The phone slept or Wi‑Fi dropped.',
 pvContinue:'Continue sending',pvCancelDelete:'Cancel and delete from TV',pvKeepsPart:'The TV keeps the part it has for 1 hour.',pvClosedTitle:'The TV stopped this connection',
 pvClosed:'The TV ended this connection: Homeboard left the TV screen, Configure from phone was opened again, or 15 minutes passed without use. {percent}% of {name} is on the TV.',pvClosedStep1:'On the TV, open Home settings → Configure from phone.',pvClosedStep2:'Scan the code again and accept it.',pvClosedStep3:'Come back here and press Continue sending.',
 pvWaitingTv:'Continue sending (waiting for the TV)',pvBusy:'The TV is receiving another video. Wait for it, or cancel it on that phone.',pvGone:'The TV no longer has this video. Send it again.',pvError:'Something went wrong. Try again.',pvAnnounce:'{percent} percent sent',pvMB:'{n} MB',pvGB:'{n} GB',pvMin:'{n} min',pvSec:'{n} s',
 videoUrlEmpty:'Paste a video address.',videoUrlScheme:'That is not a video address. Use a link that starts with http, https, rtsp or ftp.',videoUrlPassword:'Addresses with a password are not supported; Homeboard stores no passwords.',videoUrlPage:'YouTube pages can’t be played yet. Use a direct link to a video file.',videoFile:'Choose a video file.'});
Object.assign(window.PhoneStrings.th,{pvNowPlaying:'กำลังเล่นบน {tv}',pvNowPaused:'หยุดชั่วคราวบน {tv}',pvPause:'หยุดชั่วคราว',pvPlay:'เล่น',pvStopTv:'หยุดบนทีวี',pvTime:'{at} จาก {length}',pvLinkStarted:'กำลังเล่นบน {tv} ส่งลิงก์หรือวิดีโออื่นได้ทุกเมื่อ',pvSentKept:'ส่ง {name} แล้ว ทีวีจะเก็บไว้ 24 ชั่วโมงเพื่อให้ดูต่อได้',pvDisconnected:'ตัดการเชื่อมต่อจาก {tv} แล้ว ทีวีจะปิดการเชื่อมต่อเมื่อ Homeboard ออกจากหน้าจอ หรือเมื่อโทรศัพท์นี้ไม่ได้ใช้งาน 15 นาที เปิด ตั้งค่าจากโทรศัพท์ บนทีวีเพื่อเชื่อมต่อใหม่',pvTitle:'เล่นบนทีวี',pvLinkTitle:'เล่นจากลิงก์',pvLinkField:'ที่อยู่วิดีโอ',pvLinkHint:'ลิงก์ตรงไปยังไฟล์วิดีโอหรือสตรีม: http, https, rtsp หรือ ftp',pvLinkPlay:'เล่นลิงก์',
 pvFileTitle:'ส่งวิดีโอจากโทรศัพท์เครื่องนี้',pvFits:'ขณะนี้ทีวีมีที่ว่างสำหรับไฟล์ได้สูงสุด {size} ไฟล์จะถูกคัดลอกไปที่ทีวีแล้วจึงเล่น',pvFitsUnknown:'ไฟล์จะถูกคัดลอกไปที่ทีวีแล้วจึงเล่น',pvChoose:'เลือกวิดีโอ',pvChooseAnother:'เลือกไฟล์อื่น',pvChooseOther:'เลือกวิดีโออื่น',
 pvFitsOk:'✓ มีที่ว่างบนทีวีพอ (ว่าง {size})',pvTooBig:'วิดีโอนี้มีขนาด {size} แต่ขณะนี้ {tv} มีที่ว่าง {free} จึงคัดลอกไปไม่ได้',pvSendPlay:'ส่งและเล่น',
 pvKeepOpen:'เปิดหน้านี้ไว้จนกว่าวิดีโอจะถึงทีวี หากโทรศัพท์พักหน้าจอ การส่งจะหยุดชั่วคราวและคุณส่งต่อได้',pvSending:'กำลังส่งไปยัง {tv}',pvProgress:'{sent} จาก {size} · {rate}/วินาที · เหลืออีกประมาณ {left}',
 pvPlaysWhenArrived:'ทีวีจะเล่นทันทีเมื่อได้รับไฟล์ครบ',pvCancel:'ยกเลิก',pvPausedTitle:'หยุดส่งชั่วคราว',pvPaused:'ขาดการติดต่อกับทีวีที่ {percent}% ไม่มีอะไรสูญหาย',pvPausedWhy:'โทรศัพท์พักหน้าจอหรือ Wi‑Fi หลุด',
 pvContinue:'ส่งต่อ',pvCancelDelete:'ยกเลิกและลบออกจากทีวี',pvKeepsPart:'ทีวีจะเก็บส่วนที่ได้รับแล้วไว้ 1 ชั่วโมง',pvClosedTitle:'ทีวีหยุดการเชื่อมต่อนี้',
 pvClosed:'ทีวีปิดการเชื่อมต่อนี้: Homeboard ออกจากหน้าจอทีวี มีการเปิด ตั้งค่าจากโทรศัพท์ ใหม่ หรือไม่ได้ใช้งาน 15 นาที ไฟล์ {name} อยู่บนทีวีแล้ว {percent}%',pvClosedStep1:'บนทีวี เปิด ตั้งค่าหน้าหลัก → ตั้งค่าจากโทรศัพท์',pvClosedStep2:'สแกนรหัสอีกครั้งแล้วยอมรับ',pvClosedStep3:'กลับมาที่หน้านี้แล้วกด ส่งต่อ',
 pvWaitingTv:'ส่งต่อ (รอทีวี)',pvBusy:'ทีวีกำลังรับวิดีโออื่นอยู่ รอให้เสร็จ หรือยกเลิกจากโทรศัพท์เครื่องนั้น',pvGone:'ทีวีไม่มีวิดีโอนี้แล้ว กรุณาส่งอีกครั้ง',pvError:'เกิดข้อผิดพลาด ลองอีกครั้ง',pvAnnounce:'ส่งแล้ว {percent} เปอร์เซ็นต์',pvMB:'{n} MB',pvGB:'{n} GB',pvMin:'{n} นาที',pvSec:'{n} วินาที',
 videoUrlEmpty:'วางที่อยู่วิดีโอ',videoUrlScheme:'นี่ไม่ใช่ที่อยู่วิดีโอ ใช้ลิงก์ที่ขึ้นต้นด้วย http, https, rtsp หรือ ftp',videoUrlPassword:'ไม่รองรับที่อยู่ที่มีรหัสผ่าน Homeboard ไม่เก็บรหัสผ่าน',videoUrlPage:'ยังเล่นหน้า YouTube ไม่ได้ ใช้ลิงก์ตรงไปยังไฟล์วิดีโอ',videoFile:'เลือกไฟล์วิดีโอ'});

// Overview: one schematic per dashboard page (docs/plans/2026-11-17-phone-widget-editor.md).
Object.assign(window.PhoneStrings.en,{pageOf:'Page {page} of {pages}'});
Object.assign(window.PhoneStrings.th,{pageOf:'หน้า {page} จาก {pages}'});

// Live changes: saved as you go, shared with every device, undo and history (docs/plans/2026-12-12-live-sync-multi-client.md).
Object.assign(window.PhoneStrings.en,{liveSaved:'Saved on {tv}',liveSaving:'Saving…',liveWaiting:'Not saved yet',liveReverted:'{tv} did not accept that change, so this page shows what the TV has.',liveOffline:'No connection to {tv}. Changes are kept here and sent when it returns.',liveOverridden:'{who} changed this at the same time. Their change is on the TV.',liveBy:'{who}: {label}',liveUndo:'Undo',liveRedo:'Redo',liveHistory:'History',liveHistoryTitle:'Changes',liveHistoryEmpty:'No changes yet.',liveUndone:'Undid: {label}',liveRedone:'Redid: {label}',liveNothingUndo:'Nothing to undo.',liveNothingRedo:'Nothing to redo.',liveCannotUndo:'That change was edited since, so it cannot be undone.',liveRedoable:'Can be redone',liveUndoable:'Can be undone',liveYou:'you',liveRecent:'Changes by this device and others, newest first.',liveRefreshed:'{tv} changed. This page shows it.'});
Object.assign(window.PhoneStrings.th,{liveSaved:'บันทึกบน {tv} แล้ว',liveSaving:'กำลังบันทึก…',liveWaiting:'ยังไม่ได้บันทึก',liveReverted:'{tv} ไม่รับการเปลี่ยนแปลงนั้น หน้านี้จึงแสดงค่าที่อยู่บนทีวี',liveOffline:'ติดต่อ {tv} ไม่ได้ การเปลี่ยนแปลงถูกเก็บไว้ที่นี่และจะส่งเมื่อกลับมาเชื่อมต่อ',liveOverridden:'{who} เปลี่ยนค่านี้พร้อมกัน การเปลี่ยนแปลงของเขาอยู่บนทีวี',liveBy:'{who}: {label}',liveUndo:'เลิกทำ',liveRedo:'ทำซ้ำ',liveHistory:'ประวัติ',liveHistoryTitle:'การเปลี่ยนแปลง',liveHistoryEmpty:'ยังไม่มีการเปลี่ยนแปลง',liveUndone:'เลิกทำ: {label}',liveRedone:'ทำซ้ำ: {label}',liveNothingUndo:'ไม่มีอะไรให้เลิกทำ',liveNothingRedo:'ไม่มีอะไรให้ทำซ้ำ',liveCannotUndo:'การเปลี่ยนแปลงนั้นถูกแก้ไขแล้ว จึงเลิกทำไม่ได้',liveRedoable:'ทำซ้ำได้',liveUndoable:'เลิกทำได้',liveYou:'คุณ',liveRecent:'การเปลี่ยนแปลงจากอุปกรณ์นี้และอื่น ๆ ล่าสุดก่อน',liveRefreshed:'{tv} เปลี่ยนไป หน้านี้แสดงค่าล่าสุดแล้ว'});

// A request the TV turned away: it says why instead of "access ended".
Object.assign(window.PhoneStrings.en,{tvFull:'{tv} already has 5 devices connected. Disconnect one on the TV, then reconnect.',tvDenied:'{tv} did not allow this device. Choose Allow on the TV when you reconnect.'});
Object.assign(window.PhoneStrings.th,{tvFull:'{tv} มีอุปกรณ์เชื่อมต่อครบ 5 เครื่องแล้ว ตัดการเชื่อมต่อหนึ่งเครื่องบนทีวี แล้วเชื่อมต่อใหม่',tvDenied:'{tv} ไม่อนุญาตอุปกรณ์นี้ เลือก อนุญาต บนทีวีเมื่อเชื่อมต่อใหม่'});

// Adding a widget: say where it went, and add to a chosen page.
Object.assign(window.PhoneStrings.en,{addToPage:'Add a widget to page {page}',addedOnPage:'Added {name} on page {page}',alreadyOnPage:'{name} is already on page {page}',newPage:'+ New page'});
Object.assign(window.PhoneStrings.th,{addToPage:'เพิ่มวิดเจ็ตในหน้า {page}',addedOnPage:'เพิ่ม {name} ในหน้า {page} แล้ว',alreadyOnPage:'{name} อยู่ในหน้า {page} อยู่แล้ว',newPage:'+ หน้าใหม่'});

// Stream a video from this phone: the Homeboard app serves the file, the phone can sleep.
Object.assign(window.PhoneStrings.en,{pvStreamTitle:'Stream a video from this phone',pvStreamHint:'Plays at once and seeks, with nothing sent to the TV first. Your phone can sleep while it plays.',pvStreamOpen:'Open Homeboard to choose a video',pvStreamNeed:'Needs the Homeboard app on this phone. Without it, use Send a video below, which copies the file to the TV first.'});
Object.assign(window.PhoneStrings.th,{pvStreamTitle:'สตรีมวิดีโอจากโทรศัพท์เครื่องนี้',pvStreamHint:'เล่นทันทีและเลื่อนดูได้ โดยไม่ต้องส่งไฟล์ไปที่ทีวีก่อน โทรศัพท์พักหน้าจอได้ระหว่างเล่น',pvStreamOpen:'เปิด Homeboard เพื่อเลือกวิดีโอ',pvStreamNeed:'ต้องมีแอป Homeboard บนโทรศัพท์เครื่องนี้ หากไม่มี ให้ใช้ ส่งวิดีโอ ด้านล่าง ซึ่งคัดลอกไฟล์ไปที่ทีวีก่อน'});

// The same video page controls a paired TV or tablet.
Object.assign(window.PhoneStrings.en,{
 pvTitle:'Play on this device',pvStopTv:'Stop playback',
 pvSentKept:'Sent {name}. This device keeps it for 24 hours so you can carry on later.',
 pvDisconnected:'Disconnected from {tv}. Reconnect from its Home screen to continue.',
 pvFits:'Up to {size} fits on this device right now. The file is copied here, then plays.',pvFitsUnknown:'The file is copied to this device, then plays.',pvFitsOk:'✓ Fits on this device ({size} free)',
 pvKeepOpen:'Keep this page open until the video arrives. If the phone sleeps, sending pauses and you can continue.',
 pvPlaysWhenArrived:'Playback starts when the whole file arrives.',pvPaused:'Connection lost at {percent}%. The received part is kept.',pvCancelDelete:'Cancel and delete the partial file',pvKeepsPart:'The received part is kept for 1 hour.',pvClosedTitle:'Connection ended',
 pvClosed:'The connection ended. {name} is {percent}% sent.',pvClosedStep1:'On the destination device, open its phone connection.',pvClosedStep2:'Scan the code and reconnect.',pvClosedStep3:'Return here and choose Continue sending.',pvWaitingTv:'Continue sending (waiting for device)',pvBusy:'This device is receiving another video. Wait for it, or cancel it on that phone.',pvGone:'This device no longer has the video. Send it again.',
 pvStreamHint:'Plays at once and seeks, without copying the file first. Your phone can sleep while it plays.',pvStreamNeed:'Needs the Homeboard app on this phone. Without it, use Send a video below, which copies the file first.'
});
Object.assign(window.PhoneStrings.th,{
 pvTitle:'เล่นบนอุปกรณ์นี้',pvStopTv:'หยุดเล่น',
 pvSentKept:'ส่ง {name} แล้ว อุปกรณ์นี้จะเก็บไว้ 24 ชั่วโมงเพื่อให้ดูต่อได้',pvDisconnected:'ตัดการเชื่อมต่อจาก {tv} แล้ว เชื่อมต่อใหม่จากหน้าหลักของอุปกรณ์',
 pvFits:'ขณะนี้อุปกรณ์นี้มีที่ว่าง {size} ไฟล์จะถูกคัดลอกก่อนเล่น',pvFitsUnknown:'ไฟล์จะถูกคัดลอกไปยังอุปกรณ์นี้ก่อนเล่น',pvFitsOk:'✓ มีที่ว่างพอ (ว่าง {size})',
 pvKeepOpen:'เปิดหน้านี้ไว้จนกว่าวิดีโอจะมาถึง หากโทรศัพท์พักหน้าจอ การส่งจะหยุดชั่วคราวและส่งต่อได้',pvPlaysWhenArrived:'เล่นเมื่อได้รับไฟล์ครบ',pvPaused:'ขาดการเชื่อมต่อที่ {percent}% ส่วนที่ได้รับแล้วยังอยู่',pvCancelDelete:'ยกเลิกและลบส่วนที่ส่งแล้ว',pvKeepsPart:'ส่วนที่ได้รับแล้วจะเก็บไว้ 1 ชั่วโมง',pvClosedTitle:'การเชื่อมต่อสิ้นสุดแล้ว',
 pvClosed:'การเชื่อมต่อสิ้นสุดแล้ว ส่ง {name} ไปแล้ว {percent}%',pvClosedStep1:'เปิดการเชื่อมต่อโทรศัพท์บนอุปกรณ์ปลายทาง',pvClosedStep2:'สแกนรหัสและเชื่อมต่อใหม่',pvClosedStep3:'กลับมาที่นี่แล้วเลือก ส่งต่อ',pvWaitingTv:'ส่งต่อ (รออุปกรณ์)',pvBusy:'อุปกรณ์นี้กำลังรับวิดีโออื่น รอให้เสร็จหรือยกเลิกจากโทรศัพท์เครื่องนั้น',pvGone:'อุปกรณ์นี้ไม่มีวิดีโอนี้แล้ว กรุณาส่งอีกครั้ง',
 pvStreamHint:'เล่นและเลื่อนได้ทันทีโดยไม่ต้องคัดลอกไฟล์ก่อน โทรศัพท์พักหน้าจอได้ระหว่างเล่น',pvStreamNeed:'ต้องมีแอป Homeboard บนโทรศัพท์เครื่องนี้ หากไม่มี ให้ใช้ ส่งวิดีโอ ด้านล่างเพื่อคัดลอกไฟล์ก่อน'
});
Object.assign(window.PhoneStrings.en,{expiredApp:'The session with {tv} ended. Reconnect opens the Homeboard app, which reconnects this paired phone with no scan.'});
Object.assign(window.PhoneStrings.th,{expiredApp:'เซสชันกับ {tv} สิ้นสุดแล้ว กด “เชื่อมต่ออีกครั้ง” เพื่อเปิดแอป Homeboard ซึ่งจะเชื่อมต่อโทรศัพท์ที่จับคู่ไว้นี้ให้โดยไม่ต้องสแกน'});
